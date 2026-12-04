package com.digitalstore.service;

import com.digitalstore.content.FaqCatalog;
import com.digitalstore.content.InfoContentCatalog;
import com.digitalstore.content.InfoContentCatalog.SeedBlock;
import com.digitalstore.content.InfoContentCatalog.SeedPage;
import com.digitalstore.entity.FaqGroup;
import com.digitalstore.entity.FaqItem;
import com.digitalstore.entity.InfoBlock;
import com.digitalstore.entity.InfoBlockType;
import com.digitalstore.entity.InfoPage;
import com.digitalstore.entity.InfoPageStatus;
import com.digitalstore.repository.FaqItemRepository;
import com.digitalstore.repository.InfoPageRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Первичное наполнение информационного контента.
 *
 * <p>Справка, статьи и «О магазине» заполняются один раз:
 * если администратор уже создал страницы или вопросы, сервис
 * их не трогает. Поэтому удалённый из админки текст не появится
 * снова после перезапуска.</p>
 *
 * <p>Документы магазина — исключение: их нельзя удалить,
 * потому что адреса закреплены за подвалом сайта и уведомлением
 * о cookie. Поэтому недостающий документ добавляется и тогда,
 * когда остальные страницы уже есть.</p>
 */
@Service
public class ContentSeeder {

    /**
     * Темы начальных вопросов. Порядок совпадает
     * с {@link FaqCatalog#ITEMS}: каталог остался только
     * источником первичных формулировок.
     */
    private static final List<FaqGroup> FAQ_GROUPS = List.of(
            FaqGroup.ORDER,
            FaqGroup.DELIVERY,
            FaqGroup.PAYMENT,
            FaqGroup.ORDER,
            FaqGroup.ORDER,
            FaqGroup.OTHER
    );

    private static final int ORDER_STEP = 10;

    private final InfoPageRepository pageRepository;
    private final FaqItemRepository faqRepository;

    public ContentSeeder(
            InfoPageRepository pageRepository,
            FaqItemRepository faqRepository
    ) {
        this.pageRepository = pageRepository;
        this.faqRepository = faqRepository;
    }

    /**
     * @return сколько страниц и вопросов создано
     */
    @Transactional
    public SeedReport seedMissingContent() {

        return new SeedReport(
                seedPages(),
                seedFaq()
        );
    }

    /** Сколько записей создано при запуске. */
    public record SeedReport(int pages, int faqItems) {

        public boolean isEmpty() {
            return pages == 0 && faqItems == 0;
        }
    }

    // ==========================================
    // СТРАНИЦЫ
    // ==========================================

    private int seedPages() {

        LocalDateTime now = LocalDateTime.now();

        int created = 0;

        // Справка, статьи и «О магазине» наполняются один раз:
        // страницу, удалённую в админке, не нужно возвращать
        // после перезапуска.
        if (pageRepository.count() == 0) {
            created += createPages(InfoContentCatalog.PAGES, now);
        }

        // Документы магазина удалить нельзя, поэтому недостающие
        // добавляются и на работающем сайте: без них ссылки
        // в подвале и уведомление о cookie вели бы в никуда.
        created += seedMissingLegalPages(now);

        return created;
    }

    private int seedMissingLegalPages(LocalDateTime now) {

        int created = 0;

        for (SeedPage seed : InfoContentCatalog.LEGAL_PAGES) {

            if (pageRepository.findBySlug(seed.slug()).isPresent()) {
                continue;
            }

            pageRepository.save(buildPage(seed, now));

            created++;
        }

        return created;
    }

    private int createPages(List<SeedPage> seeds, LocalDateTime now) {

        int created = 0;

        for (SeedPage seed : seeds) {
            pageRepository.save(buildPage(seed, now));
            created++;
        }

        return created;
    }

    private static InfoPage buildPage(SeedPage seed, LocalDateTime now) {

        InfoPage page = new InfoPage();

        page.setSection(seed.section());
        page.setSlug(seed.slug());
        page.setTitle(seed.title());
        page.setSummary(seed.summary());
        page.setSeoTitle(seed.seoTitle());
        page.setSeoDescription(seed.seoDescription());
        page.setSortOrder(seed.sortOrder());
        page.setStatus(InfoPageStatus.PUBLISHED);
        page.setUpdatedAt(now);
        page.setPublishedAt(now);

        int order = ORDER_STEP;

        for (SeedBlock seedBlock : seed.blocks()) {

            InfoBlock block = new InfoBlock();

            block.setPage(page);
            block.setBlockType(seedBlock.type());
            block.setHeading(seedBlock.heading());
            block.setBody(sanitize(seedBlock));
            block.setLinkLabel(seedBlock.linkLabel());
            block.setLinkUrl(seedBlock.linkUrl() == null
                    ? null
                    : HtmlSanitizer.normalizeLinkUrl(
                            seedBlock.linkUrl()
                    ));
            block.setSortOrder(order);
            block.setVisible(true);

            page.getBlocks().add(block);

            order += ORDER_STEP;
        }

        return page;
    }

    private static String sanitize(SeedBlock block) {

        if (block.type() == InfoBlockType.TEXT) {
            return block.body().trim();
        }

        String body = HtmlSanitizer.sanitizeContent(block.body());

        if (body == null) {
            throw new IllegalStateException(
                    "Начальный блок пуст после очистки разметки"
            );
        }

        return body;
    }

    // ==========================================
    // ВОПРОСЫ И ОТВЕТЫ
    // ==========================================

    private int seedFaq() {

        if (faqRepository.count() > 0) {
            return 0;
        }

        LocalDateTime now = LocalDateTime.now();

        int created = 0;
        int order = ORDER_STEP;

        for (FaqCatalog.FaqItem seed : FaqCatalog.ITEMS) {

            String answer = HtmlSanitizer.sanitizeContent(
                    seed.answerHtml()
            );

            if (answer == null) {
                continue;
            }

            FaqItem item = new FaqItem();

            item.setGroup(FAQ_GROUPS.get(
                    Math.min(created, FAQ_GROUPS.size() - 1)
            ));
            item.setQuestion(seed.question());
            item.setAnswerHtml(answer);
            item.setPublished(true);
            item.setSortOrder(order);
            item.setUpdatedAt(now);

            faqRepository.save(item);

            created++;
            order += ORDER_STEP;
        }

        return created;
    }
}
