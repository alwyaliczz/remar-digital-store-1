package com.digitalstore.controller;

import com.digitalstore.entity.InfoPage;
import com.digitalstore.entity.InfoPageSection;
import com.digitalstore.entity.InfoPageStatus;
import com.digitalstore.service.CategoryService;
import com.digitalstore.service.CookieNoticeService;
import com.digitalstore.service.CookieNoticeService.CookieNotice;
import com.digitalstore.service.InfoPageService;
import com.digitalstore.service.MarketplaceService;
import com.digitalstore.service.ProductReviewService;
import com.digitalstore.service.ProductService;
import com.digitalstore.service.SeoJsonLdService;
import com.digitalstore.service.SeoService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.view.ThymeleafViewResolver;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Подвал и плашка о cookie на витрине.
 *
 * <p>Страницы вставляют только фрагмент {@code siteFooter},
 * поэтому тест рендерит главную целиком: если плашка или
 * документы окажутся вне фрагмента, они не попадут в HTML,
 * и это будет видно здесь.</p>
 */
class StorefrontFooterTemplateTest {

    private static final String BASE_URL = "https://remar.test";

    private static final String PRIVACY_HTML =
            "Сайт использует cookie. Подробнее — в разделе "
                    + "<a href=\"/legal/privacy\">"
                    + "«Политика обработки персональных данных»</a>.";

    private MockMvc mockMvc;

    private CookieNoticeService cookieNoticeService;

    @BeforeEach
    void setUp() {

        CategoryService categoryService = mock(CategoryService.class);
        ProductService productService = mock(ProductService.class);
        ProductReviewService reviewService = mock(ProductReviewService.class);
        MarketplaceService marketplaceService =
                mock(MarketplaceService.class);

        cookieNoticeService = mock(CookieNoticeService.class);

        InfoPageService infoPageService = mock(InfoPageService.class);

        when(categoryService.getAllCategories()).thenReturn(List.of());
        when(productService.getPublishedProducts()).thenReturn(List.of());
        when(productService.getBestsellerProducts()).thenReturn(List.of());
        when(reviewService.getSummaries(any())).thenReturn(Map.of());
        when(marketplaceService.getVisibleLinks()).thenReturn(List.of());

        when(infoPageService.getPublishedLegalPages()).thenReturn(List.of(
                document(1L, "privacy", "Политика обработки данных"),
                document(2L, "terms", "Пользовательское соглашение")
        ));

        mockMvc = MockMvcBuilders
                .standaloneSetup(homeController(
                        categoryService,
                        productService,
                        reviewService
                ))
                .setControllerAdvice(new StorefrontModelAdvice(
                        marketplaceService,
                        infoPageService,
                        cookieNoticeService
                ))
                .setViewResolvers(viewResolver())
                .build();
    }

    @Test
    void cookieNoticeRendersInsideFooterFragment() throws Exception {

        when(cookieNoticeService.getNotice())
                .thenReturn(new CookieNotice(PRIVACY_HTML));

        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "id=\"cookie-notice\""
                )))
                .andExpect(content().string(containsString(
                        "data-cookie-notice-accept"
                )))
                .andExpect(content().string(containsString(
                        "cookie-notice-text"
                )))
                .andExpect(content().string(containsString(
                        "Понятно"
                )))
                .andExpect(content().string(containsString(
                        "/legal/privacy"
                )));
    }

    @Test
    void cookieNoticeDisappearsWhenDisabledInSettings() throws Exception {

        when(cookieNoticeService.getNotice()).thenReturn(null);

        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString(
                        "id=\"cookie-notice\""
                ))));
    }

    @Test
    void footerListsLegalDocuments() throws Exception {

        when(cookieNoticeService.getNotice()).thenReturn(null);

        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "site-footer-legal"
                )))
                .andExpect(content().string(containsString(
                        "/legal/privacy"
                )))
                .andExpect(content().string(containsString(
                        "/legal/terms"
                )));
    }

    // ==========================================
    // ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ
    // ==========================================

    private static HomeController homeController(
            CategoryService categoryService,
            ProductService productService,
            ProductReviewService reviewService
    ) {

        return new HomeController(
                categoryService,
                productService,
                reviewService,
                new SeoService(BASE_URL),
                mock(SeoJsonLdService.class)
        );
    }

    private static ThymeleafViewResolver viewResolver() {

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

        return viewResolver;
    }

    private static InfoPage document(
            long id,
            String slug,
            String title
    ) {

        InfoPage page = new InfoPage();

        page.setId(id);
        page.setSection(InfoPageSection.LEGAL);
        page.setSlug(slug);
        page.setTitle(title);
        page.setSortOrder((int) id * 10);
        page.setStatus(InfoPageStatus.PUBLISHED);

        return page;
    }
}
