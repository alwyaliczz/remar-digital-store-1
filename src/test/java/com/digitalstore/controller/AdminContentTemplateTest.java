package com.digitalstore.controller;

import com.digitalstore.dto.FaqItemForm;
import com.digitalstore.dto.InfoBlockForm;
import com.digitalstore.dto.InfoPageForm;
import com.digitalstore.dto.MarketplaceLinkForm;
import com.digitalstore.entity.FaqGroup;
import com.digitalstore.entity.FaqItem;
import com.digitalstore.entity.InfoBlock;
import com.digitalstore.entity.InfoBlockType;
import com.digitalstore.entity.InfoPage;
import com.digitalstore.entity.InfoPageSection;
import com.digitalstore.entity.InfoPageStatus;
import com.digitalstore.entity.MarketplaceLink;
import com.digitalstore.service.FaqService;
import com.digitalstore.service.InfoPageService;
import com.digitalstore.service.MarketplaceService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.view.ThymeleafViewResolver;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.time.LocalDateTime;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Шаблоны админки контента.
 *
 * <p>Тест рендерит каждую страницу редактора: он ловит ошибки
 * разметки Thymeleaf, которые не видны при компиляции, но
 * ломают редактор в браузере.</p>
 */
class AdminContentTemplateTest {

    private MockMvc mockMvc;

    private InfoPageService infoPageService;

    private InfoPage helpPage;

    private InfoPage legalPage;

    @BeforeEach
    void setUp() {

        infoPageService = mock(InfoPageService.class);
        FaqService faqService = mock(FaqService.class);
        MarketplaceService marketplaceService =
                mock(MarketplaceService.class);

        InfoPage page = new InfoPage();

        page.setId(1L);
        page.setSection(InfoPageSection.HELP);
        page.setSlug("kak-kupit");
        page.setTitle("Как купить подписку");
        page.setSummary("Пошаговая инструкция.");
        page.setSortOrder(10);
        page.setStatus(InfoPageStatus.PUBLISHED);
        page.setUpdatedAt(LocalDateTime.of(2026, 1, 10, 10, 0));
        page.setPublishedAt(LocalDateTime.of(2026, 1, 5, 10, 0));

        helpPage = page;

        InfoBlock block = new InfoBlock();

        block.setId(11L);
        block.setBlockType(InfoBlockType.HTML);
        block.setHeading("Шаг 1");
        block.setBody("<p>Откройте каталог.</p>");
        block.setSortOrder(10);
        block.setVisible(true);

        page.getBlocks().add(block);

        InfoPageForm pageForm = new InfoPageForm();

        pageForm.setSection(InfoPageSection.HELP);
        pageForm.setSlug("kak-kupit");
        pageForm.setTitle("Как купить подписку");
        pageForm.setSummary("Пошаговая инструкция.");
        pageForm.setSortOrder(10);

        InfoPage document = new InfoPage();

        document.setId(2L);
        document.setSection(InfoPageSection.LEGAL);
        document.setSlug("privacy");
        document.setTitle("Политика обработки персональных данных");
        document.setSummary("Какие данные собирает магазин.");
        document.setSortOrder(10);
        document.setStatus(InfoPageStatus.PUBLISHED);
        document.setUpdatedAt(LocalDateTime.of(2026, 1, 12, 10, 0));
        document.setPublishedAt(LocalDateTime.of(2026, 1, 12, 10, 0));

        InfoBlock documentBlock = new InfoBlock();

        documentBlock.setId(21L);
        documentBlock.setBlockType(InfoBlockType.TEXT);
        documentBlock.setBody("<p>Мы собираем только адрес доставки.</p>");
        documentBlock.setSortOrder(10);
        documentBlock.setVisible(true);

        document.getBlocks().add(documentBlock);

        legalPage = document;

        InfoPageForm documentForm = new InfoPageForm();

        documentForm.setSection(InfoPageSection.LEGAL);
        documentForm.setSlug("privacy");
        documentForm.setTitle(document.getTitle());
        documentForm.setSummary(document.getSummary());
        documentForm.setSortOrder(10);

        InfoBlockForm blockForm = new InfoBlockForm();

        blockForm.setBlockType(InfoBlockType.HTML);
        blockForm.setHeading("Шаг 1");
        blockForm.setBody("<p>Откройте каталог.</p>");
        blockForm.setSortOrder(10);
        blockForm.setVisible(true);

        FaqItem item = new FaqItem();

        item.setId(1L);
        item.setGroup(FaqGroup.PAYMENT);
        item.setQuestion("Как проверить оплату?");
        item.setAnswerHtml("<p>Укажите номер заказа и email.</p>");
        item.setPublished(true);
        item.setSortOrder(10);
        item.setUpdatedAt(LocalDateTime.of(2026, 1, 10, 10, 0));

        FaqItemForm faqForm = new FaqItemForm();

        faqForm.setGroup(FaqGroup.PAYMENT);
        faqForm.setQuestion(item.getQuestion());
        faqForm.setAnswerHtml(item.getAnswerHtml());
        faqForm.setPublished(true);
        faqForm.setSortOrder(10);

        MarketplaceLink link = new MarketplaceLink();

        link.setId(1L);
        link.setName("Ozon");
        link.setUrl("https://www.ozon.ru/seller/remar");
        link.setNote("Официальный магазин");
        link.setSortOrder(10);
        link.setVisible(true);

        MarketplaceLinkForm linkForm = new MarketplaceLinkForm();

        linkForm.setName("Ozon");
        linkForm.setUrl(link.getUrl());
        linkForm.setNote(link.getNote());
        linkForm.setSortOrder(10);
        linkForm.setVisible(true);

        when(infoPageService.getAllPages())
                .thenReturn(List.of(page, document));
        when(infoPageService.getPage(1L)).thenReturn(page);
        when(infoPageService.getPage(2L)).thenReturn(document);
        when(infoPageService.getPageForm(1L)).thenReturn(pageForm);
        when(infoPageService.getPageForm(2L)).thenReturn(documentForm);
        when(infoPageService.getBlocks(1L)).thenReturn(List.of(block));
        when(infoPageService.getBlock(1L, 11L)).thenReturn(block);
        when(infoPageService.getBlockForm(1L, 11L))
                .thenReturn(blockForm);

        when(faqService.getAllItems()).thenReturn(List.of(item));
        when(faqService.countPublished()).thenReturn(1L);
        when(faqService.getItem(1L)).thenReturn(item);
        when(faqService.getForm(1L)).thenReturn(faqForm);

        when(marketplaceService.getAllLinks()).thenReturn(List.of(link));
        when(marketplaceService.countVisible()).thenReturn(1L);
        when(marketplaceService.getLink(1L)).thenReturn(link);
        when(marketplaceService.getForm(1L)).thenReturn(linkForm);

        ClassLoaderTemplateResolver resolver =
                new ClassLoaderTemplateResolver();

        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setCharacterEncoding("UTF-8");

        SpringTemplateEngine engine = new SpringTemplateEngine();

        engine.setTemplateResolver(resolver);

        ThymeleafViewResolver viewResolver =
                new ThymeleafViewResolver();

        viewResolver.setTemplateEngine(engine);
        viewResolver.setCharacterEncoding("UTF-8");

        mockMvc = MockMvcBuilders
                .standaloneSetup(
                        new AdminContentPageController(infoPageService),
                        new AdminFaqController(faqService),
                        new AdminMarketplaceController(marketplaceService)
                )
                .setViewResolvers(viewResolver)
                .build();

    }

    @Test
    void contentPagesRender() throws Exception {

        mockMvc.perform(get("/admin/content/pages"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/admin/content/pages/new"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/admin/content/pages/1/edit"))
                .andExpect(status().isOk());
    }

    @Test
    void legalDocumentEditorExplainsProtection() throws Exception {

        mockMvc.perform(get("/admin/content/pages/2/edit"))
                .andExpect(status().isOk())
                .andExpect(content().string(
                        containsString("Удалить его нельзя")
                ))
                .andExpect(content().string(
                        containsString("в уведомлении")
                ));
    }

    @Test
    void legalDocumentHasNoDeleteButtonInList() throws Exception {

        when(infoPageService.getAllPages()).thenReturn(List.of(legalPage));

        mockMvc.perform(get("/admin/content/pages"))
                .andExpect(status().isOk())
                .andExpect(content().string(
                        containsString("/legal/privacy")
                ))
                .andExpect(content().string(
                        not(containsString("Удалить"))
                ));
    }

    @Test
    void editablePageStillHasDeleteButton() throws Exception {

        when(infoPageService.getAllPages()).thenReturn(List.of(helpPage));

        mockMvc.perform(get("/admin/content/pages"))
                .andExpect(status().isOk())
                .andExpect(content().string(
                        containsString("Удалить страницу вместе с блоками?")
                ));
    }

    @Test
    void blockEditorRenders() throws Exception {

        mockMvc.perform(get("/admin/content/pages/1/blocks"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/admin/content/pages/1/blocks/new"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/admin/content/pages/1/blocks/11/edit"))
                .andExpect(status().isOk());
    }

    @Test
    void faqEditorRenders() throws Exception {

        mockMvc.perform(get("/admin/content/faq"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/admin/content/faq/new"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/admin/content/faq/1/edit"))
                .andExpect(status().isOk());
    }

    @Test
    void marketplaceEditorRenders() throws Exception {

        mockMvc.perform(get("/admin/content/marketplaces"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/admin/content/marketplaces/new"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/admin/content/marketplaces/1/edit"))
                .andExpect(status().isOk());
    }

    @Test
    void saveEndpointsAcceptForms() throws Exception {

        when(infoPageService.createPage(any())).thenReturn(42L);

        mockMvc.perform(post("/admin/content/pages/save")
                        .param("section", "HELP")
                        .param("slug", "kak-kupit")
                        .param("title", "Как купить")
                        .param("summary", "Пошаговая инструкция."))
                .andExpect(status().is3xxRedirection());

        mockMvc.perform(post("/admin/content/pages/1/publish"))
                .andExpect(status().is3xxRedirection());

        mockMvc.perform(post("/admin/content/faq/save")
                        .param("group", "PAYMENT")
                        .param("question", "Как проверить оплату?")
                        .param("answerHtml", "<p>Укажите номер заказа.</p>"))
                .andExpect(status().is3xxRedirection());

        mockMvc.perform(post("/admin/content/marketplaces/save")
                        .param("name", "Ozon")
                        .param("url", "https://www.ozon.ru/seller/remar"))
                .andExpect(status().is3xxRedirection());
    }
}

