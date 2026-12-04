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

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Правила редактора информационных страниц.
 *
 * <p>Проверяются ограничения, которые нельзя доверять форме:
 * занятые адреса, смена slug после публикации, публикация без
 * текста и удаление страниц, на которые ссылаются материалы.</p>
 */
class InfoPageServiceTest {

    private InfoPageRepository pageRepository;
    private InfoBlockRepository blockRepository;
    private InfoPageService service;

    @BeforeEach
    void setUp() {

        pageRepository = mock(InfoPageRepository.class);
        blockRepository = mock(InfoBlockRepository.class);
        service = new InfoPageService(pageRepository, blockRepository);

        when(pageRepository.save(any(InfoPage.class)))
                .thenAnswer(invocation -> {
                    InfoPage page = invocation.getArgument(0);
                    page.setId(99L);
                    return page;
                });
    }

    @Test
    void createPageRejectsSlugTakenByStorefrontPage() {

        InfoPageForm form = pageForm(
                InfoPageSection.HELP,
                "faq",
                "Частые вопросы"
        );

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> service.createPage(form)
        );

        assertTrue(exception.getMessage().contains("занят"));
        verify(pageRepository, never()).save(any(InfoPage.class));
    }

    @Test
    void aboutPageAlwaysUsesFixedSlug() {

        InfoPageForm form = pageForm(
                InfoPageSection.ABOUT,
                "custom-slug",
                "О магазине"
        );

        service.createPage(form);

        ArgumentCaptor<InfoPage> captor =
                ArgumentCaptor.forClass(InfoPage.class);

        verify(pageRepository).save(captor.capture());

        assertEquals("about", captor.getValue().getSlug());
        assertEquals(InfoPageSection.ABOUT, captor.getValue().getSection());
    }

    @Test
    void publishedPageKeepsItsAddress() {

        InfoPage page = page(
                1L,
                InfoPageSection.HELP,
                "kak-kupit",
                InfoPageStatus.PUBLISHED
        );

        when(pageRepository.findWithBlocksById(1L)).thenReturn(Optional.of(page));

        InfoPageForm form = pageForm(
                InfoPageSection.HELP,
                "new-address",
                page.getTitle()
        );

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> service.updatePage(1L, form)
        );

        assertTrue(exception.getMessage().contains("после публикации"));
        assertEquals("kak-kupit", page.getSlug());
    }

    @Test
    void publishRequiresVisibleBlock() {

        InfoPage page = page(
                1L,
                InfoPageSection.HELP,
                "kak-kupit",
                InfoPageStatus.DRAFT
        );

        when(pageRepository.findWithBlocksById(1L)).thenReturn(Optional.of(page));
        when(blockRepository.countByPageIdAndVisibleTrue(1L))
                .thenReturn(0L);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.publishPage(1L)
        );

        assertEquals(InfoPageStatus.DRAFT, page.getStatus());
    }

    @Test
    void publishMarksPageAndRecordsDate() {

        InfoPage page = page(
                1L,
                InfoPageSection.HELP,
                "kak-kupit",
                InfoPageStatus.DRAFT
        );

        when(pageRepository.findWithBlocksById(1L)).thenReturn(Optional.of(page));
        when(blockRepository.countByPageIdAndVisibleTrue(1L))
                .thenReturn(1L);

        service.publishPage(1L);

        assertTrue(page.isPublished());
        assertNotNull(page.getPublishedAt());
    }

    @Test
    void aboutPageCannotBeDeleted() {

        InfoPage page = page(
                1L,
                InfoPageSection.ABOUT,
                "about",
                InfoPageStatus.PUBLISHED
        );

        when(pageRepository.findWithBlocksById(1L)).thenReturn(Optional.of(page));

        assertThrows(
                IllegalArgumentException.class,
                () -> service.deletePage(1L)
        );

        verify(pageRepository, never()).delete(any(InfoPage.class));
    }

    @Test
    void pageReferencedByOtherMaterialIsProtected() {

        InfoPage page = page(
                5L,
                InfoPageSection.HELP,
                "kak-kupit",
                InfoPageStatus.PUBLISHED
        );

        InfoPage other = page(
                6L,
                InfoPageSection.ARTICLE,
                "kak-vybrat-tarif",
                InfoPageStatus.PUBLISHED
        );

        InfoBlock reference = block(
                9L,
                InfoBlockType.CTA,
                "<p>Инструкция</p>",
                true
        );

        reference.setPage(other);
        reference.setLinkLabel("Как купить");
        reference.setLinkUrl("/help/kak-kupit");

        when(pageRepository.findWithBlocksById(5L)).thenReturn(Optional.of(page));
        when(blockRepository.findAllWithLink())
                .thenReturn(List.of(reference));

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> service.deletePage(5L)
        );

        assertTrue(exception.getMessage().contains("ссылаются"));
    }

    @Test
    void blockHtmlIsSanitizedBeforeSaving() {

        InfoPage page = page(
                1L,
                InfoPageSection.HELP,
                "kak-kupit",
                InfoPageStatus.DRAFT
        );

        when(pageRepository.findWithBlocksById(1L)).thenReturn(Optional.of(page));

        InfoBlockForm form = new InfoBlockForm();

        form.setBlockType(InfoBlockType.HTML);
        form.setHeading("Шаг 1");
        form.setBody("<p>Текст</p><script>alert(1)</script>");
        form.setVisible(true);

        service.createBlock(1L, form);

        ArgumentCaptor<InfoBlock> captor =
                ArgumentCaptor.forClass(InfoBlock.class);

        verify(blockRepository).save(captor.capture());

        InfoBlock saved = captor.getValue();

        assertTrue(saved.getBody().contains("Текст"));
        assertFalse(saved.getBody().contains("script"));
        assertEquals(1L, saved.getPage().getId());
    }

    @Test
    void buttonBlockRequiresLink() {

        InfoPage page = page(
                1L,
                InfoPageSection.HELP,
                "kak-kupit",
                InfoPageStatus.DRAFT
        );

        when(pageRepository.findWithBlocksById(1L)).thenReturn(Optional.of(page));

        InfoBlockForm form = new InfoBlockForm();

        form.setBlockType(InfoBlockType.CTA);
        form.setBody("<p>Готовы?</p>");
        form.setLinkLabel("Проверить оплату");

        assertThrows(
                IllegalArgumentException.class,
                () -> service.createBlock(1L, form)
        );

        verify(blockRepository, never()).save(any(InfoBlock.class));
    }

    @Test
    void lastVisibleBlockOfPublishedPageCannotBeHidden() {

        InfoPage page = page(
                1L,
                InfoPageSection.HELP,
                "kak-kupit",
                InfoPageStatus.PUBLISHED
        );

        InfoBlock block = block(
                10L,
                InfoBlockType.TEXT,
                "Текст",
                true
        );

        block.setPage(page);

        when(blockRepository.findByIdAndPageId(10L, 1L))
                .thenReturn(Optional.of(block));
        when(blockRepository.countByPageIdAndVisibleTrue(1L))
                .thenReturn(0L);

        InfoBlockForm form = new InfoBlockForm();

        form.setBlockType(InfoBlockType.TEXT);
        form.setBody("Текст");
        form.setVisible(false);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.updateBlock(1L, 10L, form)
        );

        assertTrue(block.isVisible());
    }

    @Test
    void draftPageIsNotVisibleToCustomers() {

        InfoPage page = page(
                1L,
                InfoPageSection.HELP,
                "kak-kupit",
                InfoPageStatus.DRAFT
        );

        when(pageRepository.findBySlug("kak-kupit"))
                .thenReturn(Optional.of(page));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.getPublishedPage("kak-kupit")
        );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
    }

    // ==========================================
    // ДОКУМЕНТЫ МАГАЗИНА
    // ==========================================

    @Test
    void legalDocumentOpensOnlyThroughLegalRoute() {

        InfoPage page = page(
                3L,
                InfoPageSection.LEGAL,
                "privacy",
                InfoPageStatus.PUBLISHED
        );

        page.getBlocks().add(block(
                30L,
                InfoBlockType.TEXT,
                "Какие данные мы собираем",
                true
        ));

        when(pageRepository.findBySlug("privacy"))
                .thenReturn(Optional.of(page));

        assertEquals(
                "/legal/privacy",
                service.getPublishedLegalPage("privacy").getPublicPath()
        );

        // Справка не должна открывать документ по своему адресу:
        // иначе у страницы появится второй адрес.
        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.getPublishedPage(
                        InfoPageSection.HELP,
                        "privacy"
                )
        );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
    }

    @Test
    void legalRouteDoesNotServeHelpPages() {

        InfoPage page = page(
                1L,
                InfoPageSection.HELP,
                "kak-kupit",
                InfoPageStatus.PUBLISHED
        );

        page.getBlocks().add(block(
                31L,
                InfoBlockType.TEXT,
                "Коротко",
                true
        ));

        when(pageRepository.findBySlug("kak-kupit"))
                .thenReturn(Optional.of(page));

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> service.getPublishedLegalPage("kak-kupit")
        );

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
    }

    @Test
    void legalDocumentCannotBeDeleted() {

        InfoPage page = page(
                3L,
                InfoPageSection.LEGAL,
                "privacy",
                InfoPageStatus.PUBLISHED
        );

        when(pageRepository.findWithBlocksById(3L))
                .thenReturn(Optional.of(page));

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> service.deletePage(3L)
        );

        assertTrue(exception.getMessage().contains("закреплён"));
        verify(pageRepository, never()).delete(any(InfoPage.class));
    }

    @Test
    void publishedLegalDocumentsAreListedForFooter() {

        InfoPage privacy = page(
                3L,
                InfoPageSection.LEGAL,
                "privacy",
                InfoPageStatus.PUBLISHED
        );

        privacy.getBlocks().add(block(
                32L,
                InfoBlockType.TEXT,
                "Какие данные мы собираем",
                true
        ));

        // Опубликованный, но пустой документ в подвал не попадает:
        // посетитель увидел бы страницу без текста.
        InfoPage emptyTerms = page(
                4L,
                InfoPageSection.LEGAL,
                "terms",
                InfoPageStatus.PUBLISHED
        );

        when(pageRepository
                .findBySectionAndStatusOrderBySortOrderAscIdAsc(
                        InfoPageSection.LEGAL,
                        InfoPageStatus.PUBLISHED
                ))
                .thenReturn(List.of(privacy, emptyTerms));

        List<InfoPage> documents = service.getPublishedLegalPages();

        verify(pageRepository)
                .findBySectionAndStatusOrderBySortOrderAscIdAsc(
                        InfoPageSection.LEGAL,
                        InfoPageStatus.PUBLISHED
                );

        assertEquals(1, documents.size());
        assertEquals("privacy", documents.get(0).getSlug());
    }

    // ==========================================
    // ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ
    // ==========================================

    private static InfoPage page(
            long id,
            InfoPageSection section,
            String slug,
            InfoPageStatus status
    ) {

        InfoPage page = new InfoPage();

        page.setId(id);
        page.setSection(section);
        page.setSlug(slug);
        page.setTitle("Как купить подписку");
        page.setSummary("Пошаговая инструкция по покупке.");
        page.setSortOrder(10);
        page.setStatus(status);
        page.setUpdatedAt(LocalDateTime.now());
        page.setBlocks(new ArrayList<>());

        return page;
    }

    private static InfoBlock block(
            long id,
            InfoBlockType type,
            String body,
            boolean visible
    ) {

        InfoBlock block = new InfoBlock();

        block.setId(id);
        block.setBlockType(type);
        block.setBody(body);
        block.setVisible(visible);
        block.setSortOrder(10);

        return block;
    }

    private static InfoPageForm pageForm(
            InfoPageSection section,
            String slug,
            String title
    ) {

        InfoPageForm form = new InfoPageForm();

        form.setSection(section);
        form.setSlug(slug);
        form.setTitle(title);
        form.setSummary("Краткое описание страницы.");
        form.setSortOrder(10);

        return form;
    }
}



