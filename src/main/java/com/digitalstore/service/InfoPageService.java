package com.digitalstore.service;

import com.digitalstore.dto.InfoBlockForm;
import com.digitalstore.dto.InfoPageForm;
import com.digitalstore.entity.InfoBlock;
import com.digitalstore.entity.InfoBlockType;
import com.digitalstore.entity.InfoPage;
import com.digitalstore.entity.InfoPageSection;
import com.digitalstore.entity.InfoPageStatus;
import com.digitalstore.repository.InfoBlockRepository;
import com.digitalstore.repository.InfoPageRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Информационные страницы магазина.
 *
 * <p>Сервис держит два набора правил. Публичные методы отдают
 * только опубликованные страницы: черновик отвечает {@code 404},
 * чтобы недописанный текст не попал в поиск. Административные
 * методы проверяют то, что нельзя доверять форме: занятые
 * адреса, смену slug после публикации, публикацию без текста
 * и удаление страниц, на которые уже ссылаются материалы.</p>
 */
@Service
public class InfoPageService {

    /** Единственный slug страницы «О магазине». */
    public static final String ABOUT_SLUG = "about";

    /**
     * Адреса, занятые контроллерами и файлами сайта.
     * Страница с таким slug перекрыла бы рабочий маршрут.
     */
    private static final Set<String> RESERVED_SLUGS = Set.of(
            "help",
            "articles",
            "faq",
            "about",
            "order-check",
            "checkout",
            "product",
            "admin",
            "api",
            "css",
            "js",
            "images",
            "uploads",
            "error",
            "login",
            "logout",
            "sitemap",
            "robots",
            "llms",
            "llms-full"
    );

    /** Шаг порядка: между блоками можно вставить новый. */
    private static final int ORDER_STEP = 10;

    private final InfoPageRepository pageRepository;
    private final InfoBlockRepository blockRepository;

    public InfoPageService(
            InfoPageRepository pageRepository,
            InfoBlockRepository blockRepository
    ) {
        this.pageRepository = pageRepository;
        this.blockRepository = blockRepository;
    }

    // ==========================================
    // ВИТРИНА
    // ==========================================

    @Transactional(readOnly = true)
    public List<InfoPage> getPublishedPages(InfoPageSection section) {

        return pageRepository
                .findBySectionAndStatusOrderBySortOrderAscIdAsc(
                        section,
                        InfoPageStatus.PUBLISHED
                )
                .stream()
                .filter(InfoPage::isRenderable)
                .toList();
    }

    /**
     * Страница по slug для маршрутов {@code /help/{slug}}
     * и {@code /articles/{slug}}.
     */
    @Transactional(readOnly = true)
    public InfoPage getPublishedPage(String slug) {

        InfoPage page = pageRepository
                .findBySlug(normalizeSlug(slug))
                .orElseThrow(InfoPageService::notFound);

        if (!page.isPublished()
                || page.getSection() == null
                || page.getSection().isAbout()
                || !page.isRenderable()) {

            throw notFound();
        }

        return page;
    }

    /**
     * Страница конкретного раздела по slug.
     *
     * <p>Раздел проверяется на уровне маршрута: {@code /help/{slug}}
     * не должен открывать статью, а {@code /legal/{slug}} — материал
     * справки. Иначе у одной страницы появится второй адрес,
     * и поиск увидит дубль.</p>
     */
    @Transactional(readOnly = true)
    public InfoPage getPublishedPage(
            InfoPageSection section,
            String slug
    ) {

        InfoPage page = getPublishedPage(slug);

        if (section != null && page.getSection() != section) {
            throw notFound();
        }

        return page;
    }

    /**
     * Документ магазина для маршрута {@code /legal/{slug}}.
     *
     * <p>Маршрут обслуживает только раздел «Документы»: справка
     * и статьи не должны открываться по адресу {@code /legal/…},
     * иначе у одной страницы появится второй адрес.</p>
     */
    @Transactional(readOnly = true)
    public InfoPage getPublishedLegalPage(String slug) {

        return getPublishedPage(InfoPageSection.LEGAL, slug);
    }

    /**
     * Опубликованные документы магазина: политика обработки
     * данных и пользовательское соглашение. Из них собираются
     * ссылки в подвале и ссылка в уведомлении о cookie.
     */
    @Transactional(readOnly = true)
    public List<InfoPage> getPublishedLegalPages() {

        return getPublishedPages(InfoPageSection.LEGAL);
    }



    /**
     * Блоки страницы «О магазине»: они дополняют статический
     * шаблон, поэтому отсутствие страницы — не ошибка.
     */
    @Transactional(readOnly = true)
    public List<InfoBlock> getAboutBlocks() {

        return pageRepository
                .findBySectionAndSlug(InfoPageSection.ABOUT, ABOUT_SLUG)
                .filter(InfoPage::isPublished)
                .map(InfoPage::getVisibleBlocks)
                .orElseGet(List::of);
    }

    /**
     * Другие опубликованные материалы того же раздела:
     * блок «Читайте также» на странице.
     */
    @Transactional(readOnly = true)
    public List<InfoPage> getRelatedPages(InfoPage page, int limit) {

        if (page == null || page.getSection() == null) {
            return List.of();
        }

        return getPublishedPages(page.getSection())
                .stream()
                .filter(candidate -> !candidate.getId().equals(page.getId()))
                .limit(Math.max(0, limit))
                .toList();
    }

    // ==========================================
    // АДМИНКА: СТРАНИЦЫ
    // ==========================================

    @Transactional(readOnly = true)
    public List<InfoPage> getAllPages() {

        List<InfoPage> pages = new ArrayList<>(
                pageRepository.findAllByOrderBySortOrderAscIdAsc()
        );

        pages.sort(
                Comparator
                        .comparingInt((InfoPage page) ->
                                page.getSection() == null
                                        ? Integer.MAX_VALUE
                                        : page.getSection().ordinal())
                        .thenComparingInt(InfoPage::getSortOrder)
                        .thenComparing(page ->
                                page.getId() == null ? 0L : page.getId())
        );

        return pages;
    }

    /**
     * Страница по идентификатору вместе с блоками.
     *
     * <p>Блоки нужны шаблонам админки: карточка превью и список
     * блоков читают {@code page.visibleBlocks} уже после возврата
     * из сервиса, а {@code open-in-view} выключен.</p>
     */
    @Transactional(readOnly = true)
    public InfoPage getPage(Long id) {

        return pageRepository.findWithBlocksById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Страница не найдена"
                ));
    }

    @Transactional(readOnly = true)
    public InfoPageForm getPageForm(Long id) {

        InfoPage page = getPage(id);

        InfoPageForm form = new InfoPageForm();

        form.setSection(page.getSection());
        form.setSlug(page.getSlug());
        form.setTitle(page.getTitle());
        form.setSummary(page.getSummary());
        form.setSeoTitle(page.getSeoTitle());
        form.setSeoDescription(page.getSeoDescription());
        form.setSortOrder(page.getSortOrder());

        return form;
    }

    @Transactional
    public Long createPage(InfoPageForm form) {

        InfoPage page = new InfoPage();

        applyForm(page, form);

        page.setStatus(InfoPageStatus.DRAFT);
        page.setUpdatedAt(LocalDateTime.now());

        return pageRepository.save(page).getId();
    }

    @Transactional
    public void updatePage(Long id, InfoPageForm form) {

        InfoPage page = getPage(id);

        String slug = resolveSlug(form);

        if (page.isPublished()) {

            if (!slug.equals(page.getSlug())) {

                throw new IllegalArgumentException(
                        "Адрес страницы нельзя менять после публикации: "
                                + "он уже попал в поиск и во внешние ссылки"
                );
            }

            if (page.getSection() != form.getSection()) {

                throw new IllegalArgumentException(
                        "Раздел нельзя менять после публикации: "
                                + "изменится адрес страницы"
                );
            }
        }

        applyForm(page, form);

        page.setUpdatedAt(LocalDateTime.now());
    }

    @Transactional
    public void publishPage(Long id) {

        InfoPage page = getPage(id);

        if (page.getTitle() == null || page.getTitle().isBlank()) {

            throw new IllegalArgumentException(
                    "Нельзя опубликовать страницу без заголовка"
            );
        }

        if (page.getMetaDescription().isBlank()) {

            throw new IllegalArgumentException(
                    "Добавьте краткое описание: оно нужно "
                            + "для карточки в разделе и meta description"
            );
        }

        if (blockRepository.countByPageIdAndVisibleTrue(id) == 0) {

            throw new IllegalArgumentException(
                    "Добавьте хотя бы один видимый блок: "
                            + "пустая страница не должна попадать в поиск"
            );
        }

        if (page.getPublishedAt() == null) {
            page.setPublishedAt(LocalDateTime.now());
        }

        page.setStatus(InfoPageStatus.PUBLISHED);
        page.setUpdatedAt(LocalDateTime.now());
    }

    @Transactional
    public void unpublishPage(Long id) {

        InfoPage page = getPage(id);

        page.setStatus(InfoPageStatus.DRAFT);
        page.setUpdatedAt(LocalDateTime.now());
    }

    /**
     * Удаление страницы вместе с блоками.
     *
     * <p>Запрещено для страницы «О магазине» (её адрес занят
     * контроллером), для документов магазина (их адреса
     * закреплены за обязательными текстами) и для материалов,
     * на которые ссылаются другие блоки: иначе на сайте
     * останутся битые ссылки.</p>
     */
    @Transactional
    public void deletePage(Long id) {

        InfoPage page = getPage(id);

        if (page.getSection() != null && page.getSection().isProtected()) {

            throw new IllegalArgumentException(
                    "Страницу раздела «"
                            + page.getSection().getLabel()
                            + "» нельзя удалить: её адрес закреплён "
                            + "за магазином"
            );
        }

        String path = page.getPublicPath();

        long references = blockRepository.findAllWithLink()
                .stream()
                .filter(block -> block.getPage() == null
                        || !id.equals(block.getPage().getId()))
                .filter(block -> block.getLinkUrl() != null
                        && block.getLinkUrl().contains(path))
                .count();

        if (references > 0) {

            throw new IllegalArgumentException(
                    "На страницу ссылаются другие материалы ("
                            + references
                            + "). Уберите ссылки, затем удалите страницу"
            );
        }

        pageRepository.delete(page);
    }

    // ==========================================
    // АДМИНКА: БЛОКИ
    // ==========================================

    @Transactional(readOnly = true)
    public List<InfoBlock> getBlocks(Long pageId) {

        getPage(pageId);

        return blockRepository
                .findByPageIdOrderBySortOrderAscIdAsc(pageId);
    }

    @Transactional(readOnly = true)
    public InfoBlockForm getBlockForm(Long pageId, Long blockId) {

        InfoBlock block = getBlock(pageId, blockId);

        InfoBlockForm form = new InfoBlockForm();

        form.setBlockType(block.getBlockType());
        form.setHeading(block.getHeading());
        form.setBody(block.getBody());
        form.setLinkLabel(block.getLinkLabel());
        form.setLinkUrl(block.getLinkUrl());
        form.setSortOrder(block.getSortOrder());
        form.setVisible(block.isVisible());

        return form;
    }

    @Transactional(readOnly = true)
    public InfoBlock getBlock(Long pageId, Long blockId) {

        return blockRepository
                .findByIdAndPageId(blockId, pageId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Блок не найден"
                ));
    }

    @Transactional
    public void createBlock(Long pageId, InfoBlockForm form) {

        InfoPage page = getPage(pageId);

        InfoBlock block = new InfoBlock();

        block.setPage(page);

        applyBlockForm(block, form);

        block.setSortOrder(nextSortOrder(pageId, form.getSortOrder()));

        blockRepository.save(block);

        touch(page);
    }

    @Transactional
    public void updateBlock(
            Long pageId,
            Long blockId,
            InfoBlockForm form
    ) {

        InfoBlock block = getBlock(pageId, blockId);

        applyBlockForm(block, form);

        if (form.getSortOrder() != null) {
            block.setSortOrder(form.getSortOrder());
        }

        // Скрыли последний видимый блок опубликованной страницы —
        // страница останется без текста. Возвращаем блок обратно.
        if (!block.isVisible()
                && block.getPage().isPublished()
                && blockRepository.countByPageIdAndVisibleTrue(pageId) == 0) {

            block.setVisible(true);

            throw new IllegalArgumentException(
                    "Нельзя скрыть последний видимый блок "
                            + "опубликованной страницы. "
                            + "Сначала снимите страницу с публикации"
            );
        }

        touch(block.getPage());
    }

    @Transactional
    public void deleteBlock(Long pageId, Long blockId) {

        InfoBlock block = getBlock(pageId, blockId);

        if (block.isVisible()
                && block.getPage().isPublished()
                && blockRepository.countByPageIdAndVisibleTrue(pageId) <= 1) {

            throw new IllegalArgumentException(
                    "Нельзя удалить последний видимый блок "
                            + "опубликованной страницы. "
                            + "Сначала снимите страницу с публикации"
            );
        }

        InfoPage page = block.getPage();

        blockRepository.delete(block);

        touch(page);
    }

    /**
     * Меняет блок местами с соседним.
     *
     * @param delta {@code -1} — выше, {@code 1} — ниже
     */
    @Transactional
    public void moveBlock(Long pageId, Long blockId, int delta) {

        List<InfoBlock> blocks = new ArrayList<>(
                blockRepository
                        .findByPageIdOrderBySortOrderAscIdAsc(pageId)
        );

        int index = -1;

        for (int position = 0; position < blocks.size(); position++) {

            if (blocks.get(position).getId().equals(blockId)) {
                index = position;
                break;
            }
        }

        int target = index + delta;

        if (index < 0 || target < 0 || target >= blocks.size()) {
            return;
        }

        InfoBlock moved = blocks.remove(index);

        blocks.add(target, moved);

        for (int position = 0; position < blocks.size(); position++) {
            blocks.get(position).setSortOrder((position + 1) * ORDER_STEP);
        }

        touch(blocks.get(0).getPage());
    }

    // ==========================================
    // ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ
    // ==========================================

    private void applyForm(InfoPage page, InfoPageForm form) {

        String slug = resolveSlug(form);

        assertSlugAvailable(slug, form.getSection(), page.getId());

        page.setSection(form.getSection());
        page.setSlug(slug);
        page.setTitle(trim(form.getTitle()));

        page.setSummary(trimToNull(form.getSummary()));
        page.setSeoTitle(trimToNull(form.getSeoTitle()));
        page.setSeoDescription(trimToNull(form.getSeoDescription()));

        page.setSortOrder(
                form.getSortOrder() == null ? 0 : form.getSortOrder()
        );
    }

    /**
     * У страницы «О магазине» адрес фиксирован: раздел
     * обслуживает отдельный маршрут {@code /about}.
     */
    private static String resolveSlug(InfoPageForm form) {

        if (form.getSection() == InfoPageSection.ABOUT) {
            return ABOUT_SLUG;
        }

        return normalizeSlug(form.getSlug());
    }

    private void assertSlugAvailable(
            String slug,
            InfoPageSection section,
            Long currentId
    ) {

        if (section != InfoPageSection.ABOUT
                && RESERVED_SLUGS.contains(slug)) {

            throw new IllegalArgumentException(
                    "Адрес «/" + slug + "» занят страницей магазина. "
                            + "Выберите другой slug"
            );
        }

        boolean duplicate = currentId == null
                ? pageRepository.existsBySlug(slug)
                : pageRepository.existsBySlugAndIdNot(slug, currentId);

        if (duplicate) {

            throw new IllegalArgumentException(
                    "Страница с адресом «/" + slug + "» уже существует"
            );
        }

        if (section == InfoPageSection.ABOUT
                && currentId == null
                && pageRepository.countBySection(InfoPageSection.ABOUT) > 0) {

            throw new IllegalArgumentException(
                    "Страница «О магазине» уже создана: "
                            + "редактируйте её блоки"
            );
        }
    }

    private void applyBlockForm(InfoBlock block, InfoBlockForm form) {

        InfoBlockType type = form.getBlockType();

        String rawBody = trim(form.getBody());

        String body = type == InfoBlockType.TEXT
                ? rawBody
                : HtmlSanitizer.sanitizeContent(rawBody);

        if (body == null || body.isBlank()) {

            throw new IllegalArgumentException(
                    "Заполните текст блока"
            );
        }

        String linkLabel = trimToNull(form.getLinkLabel());
        String linkUrl = HtmlSanitizer.normalizeLinkUrl(form.getLinkUrl());

        if (type.isLink()) {

            if (linkLabel == null) {

                throw new IllegalArgumentException(
                        "Для кнопки укажите подпись"
                );
            }

            if (linkUrl == null) {

                throw new IllegalArgumentException(
                        "Для кнопки укажите ссылку"
                );
            }
        }

        block.setBlockType(type);
        block.setHeading(trimToNull(form.getHeading()));
        block.setBody(body);
        block.setLinkLabel(linkUrl == null ? null : linkLabel);
        block.setLinkUrl(linkUrl);
        block.setVisible(form.isVisible());
    }

    private int nextSortOrder(Long pageId, Integer requested) {

        if (requested != null && requested > 0) {
            return requested;
        }

        return blockRepository.findMaxSortOrder(pageId) + ORDER_STEP;
    }

    private void touch(InfoPage page) {

        if (page != null) {
            page.setUpdatedAt(LocalDateTime.now());
        }
    }

    private static ResponseStatusException notFound() {

        return new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Страница не найдена"
        );
    }

    static String normalizeSlug(String slug) {

        return slug == null
                ? ""
                : slug.trim().toLowerCase(Locale.ROOT);
    }

    private static String trim(String value) {

        return value == null ? "" : value.trim();
    }

    private static String trimToNull(String value) {

        if (value == null) {
            return null;
        }

        String trimmed = value.trim();

        return trimmed.isEmpty() ? null : trimmed;
    }
}



