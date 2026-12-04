package com.digitalstore.controller;

import com.digitalstore.entity.Category;
import com.digitalstore.entity.FaqGroup;
import com.digitalstore.entity.FaqItem;
import com.digitalstore.entity.InfoBlock;
import com.digitalstore.entity.InfoBlockType;
import com.digitalstore.entity.InfoPage;
import com.digitalstore.entity.InfoPageSection;
import com.digitalstore.entity.InfoPageStatus;
import com.digitalstore.entity.MarketplaceLink;
import com.digitalstore.entity.Product;
import com.digitalstore.entity.ProductImage;
import com.digitalstore.entity.ProductVariant;
import com.digitalstore.entity.SiteSettings;
import com.digitalstore.repository.ProductImageRepository;
import com.digitalstore.repository.ProductRepository;
import com.digitalstore.repository.ProductVariantRepository;
import com.digitalstore.service.CategoryService;
import com.digitalstore.service.FaqService;
import com.digitalstore.service.InfoPageService;
import com.digitalstore.service.MarketplaceService;
import com.digitalstore.service.SeoJsonLdService;
import com.digitalstore.service.SeoService;
import com.digitalstore.service.SiteSettingsService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.view.ThymeleafViewResolver;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Публичные SEO- и ИИ-артефакты сайта: карта сайта, robots.txt,
 * llms.txt, страницы FAQ, «О магазине», справки и статей.
 */
class SeoEndpointsTest {

    private static final String BASE_URL = "https://remar.test";

    private static final String MARKETPLACE_URL =
            "https://www.ozon.ru/seller/remar";

    private MockMvc mockMvc;

    private FaqItem paymentQuestion;

    @BeforeEach
    void setUp() {

        ProductRepository productRepository =
                mock(ProductRepository.class);
        ProductImageRepository imageRepository =
                mock(ProductImageRepository.class);
        ProductVariantRepository variantRepository =
                mock(ProductVariantRepository.class);
        CategoryService categoryService = mock(CategoryService.class);
        SiteSettingsService siteSettingsService =
                mock(SiteSettingsService.class);
        MarketplaceService marketplaceService =
                mock(MarketplaceService.class);
        FaqService faqService = mock(FaqService.class);
        InfoPageService infoPageService = mock(InfoPageService.class);

        Category category = new Category();
        category.setId(1L);
        category.setName("Нейросети");
        category.setSlug("ai");

        Product product = new Product();
        product.setId(7L);
        product.setName("ChatGPT Plus & Pro");
        product.setSlug("chatgpt-plus");
        product.setDescription("Подписка на ChatGPT");
        product.setPublished(true);
        product.setCategory(category);
        product.setImageUrl("/uploads/products/chatgpt.webp");
        product.setUpdatedAt(LocalDateTime.of(2026, 1, 15, 10, 0));

        ProductImage image = new ProductImage();
        image.setProduct(product);
        image.setUrl("/uploads/products/chatgpt-plus.webp");
        image.setSortOrder(0);

        ProductVariant variant = new ProductVariant();
        variant.setName("Plus, 1 месяц");
        variant.setPrice(new BigDecimal("1990"));
        variant.setActive(true);

        ProductVariantRepository.VariantStats stats =
                mock(ProductVariantRepository.VariantStats.class);

        when(stats.getProductId()).thenReturn(7L);
        when(stats.getMinActivePrice())
                .thenReturn(new BigDecimal("1990"));

        when(productRepository.findByPublishedTrue())
                .thenReturn(List.of(product));
        when(imageRepository
                .findAllByOrderByProductIdAscSortOrderAscIdAsc())
                .thenReturn(List.of(image));
        when(variantRepository.findStatsByProductIds(any()))
                .thenReturn(List.of(stats));
        when(variantRepository.findByProductIdAndActiveTrue(7L))
                .thenReturn(List.of(variant));
        when(categoryService.getAllCategories())
                .thenReturn(List.of(category));

        SiteSettings settings = new SiteSettings();
        settings.setTelegramUrl("https://t.me/remar_support");
        settings.setMaxUrl("https://max.ru/remar_support");
        settings.setSinceYear(2021);
        settings.setCompletedOrders(4200);

        when(siteSettingsService.getSettings()).thenReturn(settings);

        MarketplaceLink marketplace = new MarketplaceLink();
        marketplace.setId(1L);
        marketplace.setName("Ozon");
        marketplace.setUrl(MARKETPLACE_URL);
        marketplace.setNote("Официальный магазин продавца");
        marketplace.setSortOrder(10);
        marketplace.setVisible(true);

        when(marketplaceService.getVisibleLinks())
                .thenReturn(List.of(marketplace));
        when(marketplaceService.getSameAsUrls())
                .thenReturn(List.of(MARKETPLACE_URL));

        paymentQuestion = faqItem(
                1L,
                FaqGroup.PAYMENT,
                "Как проверить, прошла ли оплата?",
                "<p>Откройте страницу "
                        + "<a href=\"/order-check\">проверки оплаты</a> "
                        + "и укажите номер заказа и email.</p>"
        );

        FaqItem deliveryQuestion = faqItem(
                2L,
                FaqGroup.DELIVERY,
                "Как я получу товар после оплаты?",
                "<p>Напишите менеджеру в Telegram или MAX.</p>"
        );

        when(faqService.getPublishedItems())
                .thenReturn(List.of(paymentQuestion, deliveryQuestion));
        when(faqService.getPublishedGroups())
                .thenReturn(List.of(
                        new FaqService.FaqGroupView(
                                FaqGroup.PAYMENT,
                                List.of(paymentQuestion)
                        ),
                        new FaqService.FaqGroupView(
                                FaqGroup.DELIVERY,
                                List.of(deliveryQuestion)
                        )
                ));

        InfoPage helpPage = infoPage(
                1L,
                InfoPageSection.HELP,
                "kak-kupit",
                "Как купить подписку в REMAR",
                "Пошагово: выбрать тариф, оформить заказ, оплатить.",
                List.of(
                        block(
                                1L,
                                InfoBlockType.TEXT,
                                "Коротко",
                                "Покупка занимает несколько минут.",
                                null,
                                null
                        ),
                        block(
                                2L,
                                InfoBlockType.HTML,
                                "Шаг 1",
                                "<p>Откройте каталог и сравните тарифы.</p>",
                                null,
                                null
                        ),
                        block(
                                3L,
                                InfoBlockType.CTA,
                                null,
                                "<p>Готовы выбрать подписку?</p>",
                                "Перейти в каталог",
                                "/"
                        )
                )
        );

        InfoPage articlePage = infoPage(
                2L,
                InfoPageSection.ARTICLE,
                "kak-vybrat-tarif",
                "Как выбрать тариф подписки",
                "Срок, состав и цена за месяц использования.",
                List.of(block(
                        4L,
                        InfoBlockType.TEXT,
                        "Срок действия",
                        "Сначала определите, на сколько нужен сервис.",
                        null,
                        null
                ))
        );

        InfoBlock aboutBlock = block(
                5L,
                InfoBlockType.HTML,
                "Как мы работаем",
                "<p>REMAR продаёт цифровые товары.</p>",
                null,
                null
        );

        InfoPage privacyPage = infoPage(
                3L,
                InfoPageSection.LEGAL,
                "privacy",
                "Политика обработки персональных данных",
                "Какие данные собирает магазин и зачем.",
                List.of(block(
                        6L,
                        InfoBlockType.HTML,
                        "Какие данные мы собираем",
                        "<p>Имя, email и номер заказа.</p>",
                        null,
                        null
                ))
        );

        InfoPage termsPage = infoPage(
                4L,
                InfoPageSection.LEGAL,
                "terms",
                "Пользовательское соглашение",
                "Правила покупки цифровых товаров в REMAR.",
                List.of(block(
                        7L,
                        InfoBlockType.TEXT,
                        "Оплата и получение",
                        "Товар передаётся после подтверждения платежа.",
                        null,
                        null
                ))
        );

        when(infoPageService.getPublishedPages(InfoPageSection.HELP))
                .thenReturn(List.of(helpPage));
        when(infoPageService.getPublishedPages(InfoPageSection.ARTICLE))
                .thenReturn(List.of(articlePage));
        when(infoPageService.getPublishedPages(InfoPageSection.LEGAL))
                .thenReturn(List.of(privacyPage, termsPage));
        when(infoPageService.getPublishedPage(
                InfoPageSection.HELP,
                "kak-kupit"
        )).thenReturn(helpPage);
        when(infoPageService.getPublishedPage(
                InfoPageSection.ARTICLE,
                "kak-kupit"
        )).thenThrow(new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Страница не найдена"
        ));
        when(infoPageService.getPublishedPage(
                InfoPageSection.HELP,
                "draft"
        )).thenThrow(new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Страница не найдена"
        ));
        // Документ не должен открываться по адресу справки.
        when(infoPageService.getPublishedPage(
                InfoPageSection.HELP,
                "privacy"
        )).thenThrow(new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Страница не найдена"
        ));
        when(infoPageService.getPublishedLegalPage("privacy"))
                .thenReturn(privacyPage);
        when(infoPageService.getPublishedLegalPage("terms"))
                .thenReturn(termsPage);
        when(infoPageService.getPublishedLegalPage("kak-kupit"))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Страница не найдена"
                ));
        when(infoPageService.getAboutBlocks())
                .thenReturn(List.of(aboutBlock));
        when(infoPageService.getRelatedPages(any(), anyInt()))
                .thenReturn(List.of());

        ObjectMapper mapper = JsonMapper.builder().build();

        SeoJsonLdService jsonLdService = new SeoJsonLdService(
                mapper,
                siteSettingsService,
                marketplaceService,
                BASE_URL
        );

        SeoService seoService = new SeoService(BASE_URL);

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
                        new FaqController(
                                seoService,
                                jsonLdService,
                                faqService
                        ),
                        new AboutController(
                                seoService,
                                jsonLdService,
                                siteSettingsService,
                                infoPageService,
                                marketplaceService
                        ),
                        new InfoPagesController(
                                infoPageService,
                                faqService,
                                seoService,
                                jsonLdService
                        ),
                        new SitemapController(
                                productRepository,
                                imageRepository,
                                infoPageService,
                                BASE_URL
                        ),
                        new RobotsController(BASE_URL),
                        new LlmsTxtController(
                                productRepository,
                                variantRepository,
                                categoryService,
                                siteSettingsService,
                                faqService,
                                infoPageService,
                                marketplaceService,
                                BASE_URL
                        )
                )
                .setViewResolvers(viewResolver)
                .build();
    }

    // ==========================================
    // ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ
    // ==========================================

    private static FaqItem faqItem(
            long id,
            FaqGroup group,
            String question,
            String answerHtml
    ) {

        FaqItem item = new FaqItem();

        item.setId(id);
        item.setGroup(group);
        item.setQuestion(question);
        item.setAnswerHtml(answerHtml);
        item.setPublished(true);
        item.setSortOrder((int) id * 10);
        item.setUpdatedAt(LocalDateTime.of(2026, 1, 10, 10, 0));

        return item;
    }

    private static InfoBlock block(
            long id,
            InfoBlockType type,
            String heading,
            String body,
            String linkLabel,
            String linkUrl
    ) {

        InfoBlock block = new InfoBlock();

        block.setId(id);
        block.setBlockType(type);
        block.setHeading(heading);
        block.setBody(body);
        block.setLinkLabel(linkLabel);
        block.setLinkUrl(linkUrl);
        block.setSortOrder((int) id * 10);
        block.setVisible(true);

        return block;
    }

    private static InfoPage infoPage(
            long id,
            InfoPageSection section,
            String slug,
            String title,
            String summary,
            List<InfoBlock> blocks
    ) {

        InfoPage page = new InfoPage();

        page.setId(id);
        page.setSection(section);
        page.setSlug(slug);
        page.setTitle(title);
        page.setSummary(summary);
        page.setSortOrder((int) id * 10);
        page.setStatus(InfoPageStatus.PUBLISHED);
        page.setUpdatedAt(LocalDateTime.of(2026, 1, 10, 9, 0));
        page.setPublishedAt(LocalDateTime.of(2026, 1, 5, 9, 0));
        page.setBlocks(new ArrayList<>(blocks));

        return page;
    }

    @Test
    void sitemapListsPagesInfoPagesProductsAndImages() throws Exception {

        String xml = textOf("/sitemap.xml");

        assertTrue(xml.contains("<loc>" + BASE_URL + "/</loc>"));
        assertTrue(xml.contains("<loc>" + BASE_URL + "/faq</loc>"));
        assertTrue(xml.contains("<loc>" + BASE_URL + "/about</loc>"));
        assertTrue(xml.contains("<loc>" + BASE_URL + "/help</loc>"));
        assertTrue(xml.contains("<loc>" + BASE_URL + "/articles</loc>"));
        assertTrue(xml.contains(
                "<loc>" + BASE_URL + "/help/kak-kupit</loc>"
        ));
        assertTrue(xml.contains(
                "<loc>" + BASE_URL + "/articles/kak-vybrat-tarif</loc>"
        ));
        assertTrue(xml.contains(
                "<loc>" + BASE_URL + "/legal/privacy</loc>"
        ));
        assertTrue(xml.contains(
                "<loc>" + BASE_URL + "/legal/terms</loc>"
        ));
        assertTrue(xml.contains("<lastmod>2026-01-10</lastmod>"));
        assertTrue(xml.contains(
                "<loc>" + BASE_URL + "/product/chatgpt-plus</loc>"
        ));
        assertTrue(xml.contains(
                "<image:loc>" + BASE_URL
                        + "/uploads/products/chatgpt-plus.webp</image:loc>"
        ));
        assertTrue(xml.contains(
                "<image:title>ChatGPT Plus &amp; Pro</image:title>"
        ));
    }

    @Test
    void robotsAllowsAiCrawlersAndPointsToSitemap() throws Exception {

        String robots = textOf("/robots.txt");

        assertTrue(robots.contains("User-agent: *"));
        assertTrue(robots.contains("Allow: /"));
        assertTrue(robots.contains("Disallow: /admin/"));
        assertTrue(robots.contains("User-agent: GPTBot"));
        assertTrue(robots.contains(
                "Sitemap: " + BASE_URL + "/sitemap.xml"
        ));
    }

    @Test
    void faqPageRendersPublishedQuestionsAndFaqJsonLd() throws Exception {

        String html = textOf("/faq");

        assertTrue(html.contains(paymentQuestion.getQuestion()));
        assertTrue(html.contains("\"@type\":\"FAQPage\""));
        assertTrue(html.contains("\"@type\":\"Question\""));
        assertTrue(html.contains("id=\"payment\""));
        assertFalse(html.contains("name=\"robots\" content=\"noindex"));
    }

    @Test
    void aboutPageRendersOrganizationMarketplacesAndCmsBlocks()
            throws Exception {

        String html = textOf("/about");
        String flat = html.replaceAll("\\s+", " ");

        assertTrue(flat.contains("\"@type\":\"OnlineStore\""));
        assertTrue(flat.contains("\"@type\":\"AboutPage\""));
        assertTrue(flat.contains("\"@type\":\"BreadcrumbList\""));
        assertTrue(flat.contains("\"foundingDate\":\"2021\""));

        assertTrue(flat.contains(
                "rel=\"canonical\" href=\"" + BASE_URL + "/about\""
        ));

        assertTrue(flat.contains("https://t.me/remar_support"));
        assertTrue(flat.contains("https://max.ru/remar_support"));

        assertTrue(flat.contains(MARKETPLACE_URL));
        assertTrue(flat.contains("Где ещё купить"));
        assertTrue(flat.contains("REMAR продаёт цифровые товары"));
    }

    @Test
    void llmsTxtListsCatalogFaqInfoPagesAndMarketplaces()
            throws Exception {

        String text = textOf("/llms.txt");

        assertTrue(text.startsWith("# REMAR"));
        assertTrue(text.contains("## Каталог"));
        assertTrue(text.contains(
                "[ChatGPT Plus & Pro](" + BASE_URL
                        + "/product/chatgpt-plus)"
        ));
        assertTrue(text.contains("1990 ₽"));

        assertTrue(text.contains("## Вопросы и ответы"));
        assertTrue(text.contains(paymentQuestion.getQuestion()));

        assertTrue(text.contains("## Страницы"));
        assertTrue(text.contains("(" + BASE_URL + "/help)"));
        assertTrue(text.contains("(" + BASE_URL + "/articles)"));
        assertTrue(text.contains("(" + BASE_URL + "/help/kak-kupit)"));
        assertTrue(text.contains("(" + BASE_URL + "/legal/privacy)"));
        assertTrue(text.contains("(" + BASE_URL + "/legal/terms)"));

        assertTrue(text.contains("## Где ещё купить"));
        assertTrue(text.contains(MARKETPLACE_URL));

        assertTrue(text.contains("## Контакты"));
        assertTrue(text.contains("Telegram: https://t.me/remar_support"));
    }

    @Test
    void helpHubListsPublishedMaterials() throws Exception {

        String html = textOf("/help");

        assertTrue(html.contains("Как купить подписку в REMAR"));
        assertTrue(html.contains("/help/kak-kupit"));
        assertTrue(html.contains("Оплата"));
        assertTrue(html.contains("href=\"/faq#payment\""));
        assertTrue(html.contains("href=\"/help/kak-kupit\""));
    }

    @Test
    void articlesHubListsArticles() throws Exception {

        String html = textOf("/articles");

        assertTrue(html.contains("Как выбрать тариф подписки"));
        assertTrue(html.contains("/articles/kak-vybrat-tarif"));
    }

    @Test
    void infoPageRendersArticleJsonLdAndBlocks() throws Exception {

        String html = textOf("/help/kak-kupit");
        String flat = html.replaceAll("\\s+", " ");

        assertTrue(flat.contains("\"@type\":\"Article\""));
        assertTrue(flat.contains("\"@type\":\"BreadcrumbList\""));
        assertTrue(flat.contains(
                "rel=\"canonical\" href=\""
                        + BASE_URL + "/help/kak-kupit\""
        ));

        assertTrue(flat.contains("Шаг 1"));
        assertTrue(flat.contains("Откройте каталог и сравните тарифы"));
        assertTrue(flat.contains("Перейти в каталог"));

        assertFalse(flat.contains("name=\"robots\" content=\"noindex"));
    }

    @Test
    void draftPageIsNotAvailable() throws Exception {

        mockMvc.perform(get("/help/draft"))
                .andExpect(status().isNotFound());
    }

    // ==========================================
    // ДОКУМЕНТЫ МАГАЗИНА
    // ==========================================

    @Test
    void legalPageRendersWithoutHubLink() throws Exception {

        String html = textOf("/legal/privacy");
        String flat = html.replaceAll("\\s+", " ");

        assertTrue(flat.contains("Политика обработки персональных данных"));
        assertTrue(flat.contains("Имя, email и номер заказа"));
        assertTrue(flat.contains("\"@type\":\"Article\""));
        assertTrue(flat.contains(
                "rel=\"canonical\" href=\""
                        + BASE_URL + "/legal/privacy\""
        ));

        // У раздела «Документы» нет страницы-списка: ссылка
        // на /legal вела бы в никуда.
        assertFalse(flat.contains("href=\"/legal\""));

        assertFalse(flat.contains("name=\"robots\" content=\"noindex"));
    }

    @Test
    void shortLegalAliasesRedirectToCanonicalUrls() throws Exception {

        mockMvc.perform(get("/privacy"))
                .andExpect(status().isMovedPermanently())
                .andExpect(header().string("Location", "/legal/privacy"));

        mockMvc.perform(get("/terms"))
                .andExpect(status().isMovedPermanently())
                .andExpect(header().string("Location", "/legal/terms"));
    }

    @Test
    void legalPageIsNotAvailableThroughHelpRoute() throws Exception {

        mockMvc.perform(get("/help/privacy"))
                .andExpect(status().isNotFound());
    }

    @Test
    void helpPageIsNotAvailableThroughLegalRoute() throws Exception {

        mockMvc.perform(get("/legal/kak-kupit"))
                .andExpect(status().isNotFound());
    }

    // ==========================================
    // ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ
    // ==========================================

    private String textOf(String path) throws Exception {

        MvcResult result = mockMvc
                .perform(get(path))
                .andExpect(status().isOk())
                .andReturn();

        String body = result.getResponse()
                .getContentAsString(StandardCharsets.UTF_8);

        assertFalse(body.isBlank(), "Пустой ответ: " + path);

        return body;
    }
}


