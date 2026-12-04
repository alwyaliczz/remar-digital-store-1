package com.digitalstore.controller;

import com.digitalstore.dto.ReviewSummary;
import com.digitalstore.entity.Category;
import com.digitalstore.entity.Product;
import com.digitalstore.service.CategoryService;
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

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class StorefrontBestsellerTemplateTest {

    private static final String BASE_URL = "https://remar.test";

    private MockMvc mockMvc;

    private CategoryService categoryService;
    private ProductService productService;
    private ProductReviewService reviewService;

    private Category category;

    @BeforeEach
    void setUp() {

        categoryService = mock(CategoryService.class);
        productService = mock(ProductService.class);
        reviewService = mock(ProductReviewService.class);

        category = new Category();
        category.setId(1L);
        category.setName("Нейросети");
        category.setSlug("ai");

        HomeController homeController = new HomeController(
                categoryService,
                productService,
                reviewService,
                new SeoService(BASE_URL),
                mock(SeoJsonLdService.class)
        );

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
                .standaloneSetup(homeController)
                .setViewResolvers(viewResolver)
                .build();
    }

    @Test
    void rendersBestsellerCarouselWithRanksAndNavigation() throws Exception {

        List<Product> bestsellers = new ArrayList<>();
        Map<Long, BigDecimal> minimumPrices = new HashMap<>();
        Map<Long, ReviewSummary> summaries = new HashMap<>();

        for (long index = 1; index <= 5; index++) {

            Product product = new Product();

            product.setId(index);
            product.setName("Хит " + index);
            product.setSlug("hit-" + index);
            product.setDescription("Описание " + index);
            product.setActive(true);
            product.setPublished(true);
            product.setBestseller(true);
            product.setBestsellerOrder((int) index);
            product.setCategory(category);

            bestsellers.add(product);

            minimumPrices.put(index, new BigDecimal("1990"));
            summaries.put(index, new ReviewSummary(3, 14));
        }

        when(categoryService.getAllCategories())
                .thenReturn(List.of(category));

        when(productService.getPublishedProducts())
                .thenReturn(List.of());

        when(productService.getBestsellerProducts())
                .thenReturn(bestsellers);

        when(productService.getMinimumPrice(any()))
                .thenAnswer(invocation -> minimumPrices.get(
                        invocation.getArgument(0, Long.class)
                ));

        when(reviewService.getSummaries(any()))
                .thenReturn(summaries);

        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "remar-bestsellers"
                )))
                .andExpect(content().string(containsString(
                        "data-bestsellers-track"
                )))
                .andExpect(content().string(containsString(
                        "data-bestsellers-next"
                )))
                .andExpect(content().string(containsString(
                        "product-bestseller-badge"
                )))
                .andExpect(content().string(containsString("ХИТ")))
                .andExpect(content().string(containsString(
                        ">01</span>"
                )))
                .andExpect(content().string(containsString(
                        ">05</span>"
                )))
                .andExpect(content().string(containsString(
                        "bestsellers.js"
                )));
    }

    @Test
    void hidesBestsellersWhenCategoryIsSelected() throws Exception {

        when(categoryService.getCategoryBySlug("ai"))
                .thenReturn(category);

        when(productService.getProductsByCategory(1L))
                .thenReturn(List.of());

        mockMvc.perform(get("/").param("category", "ai"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString(
                        "remar-bestsellers"
                ))));

        verify(productService, never()).getBestsellerProducts();
    }

    @Test
    void hidesBestsellersWhenSearchIsActive() throws Exception {

        when(productService.searchProducts("kling", null))
                .thenReturn(List.of());

        mockMvc.perform(get("/").param("q", "kling"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString(
                        "remar-bestsellers"
                ))));

        verify(productService, never()).getBestsellerProducts();
    }
    // ==========================================
    // SEO-РАЗМЕТКА ГЛАВНОЙ
    // ==========================================

    @Test
    void rendersIndexableSeoMetaOnHomePage() throws Exception {

        when(categoryService.getAllCategories())
                .thenReturn(List.of(category));

        when(productService.getPublishedProducts())
                .thenReturn(List.of());

        when(productService.getBestsellerProducts())
                .thenReturn(List.of());

        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "<meta name=\"robots\" content=\"index, follow\" />"
                )))
                .andExpect(content().string(containsString(
                        "property=\"og:type\" content=\"website\""
                )))
                .andExpect(content().string(containsString(BASE_URL + "/")));
    }

    /**
     * Страница результатов поиска зависит от запроса,
     * поэтому в индекс не отдаётся, но её ссылки обходятся.
     */
    @Test
    void marksSearchResultPageAsNoindex() throws Exception {

        when(productService.searchProducts("kling", null))
                .thenReturn(List.of());

        mockMvc.perform(get("/").param("q", "kling"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "<meta name=\"robots\" content=\"noindex, follow\" />"
                )));
    }
}
