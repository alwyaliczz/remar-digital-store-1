
package com.digitalstore.controller;

import com.digitalstore.dto.AdminReviewForm;
import com.digitalstore.dto.ReviewForm;
import com.digitalstore.dto.ReviewSummary;
import com.digitalstore.entity.Category;
import com.digitalstore.entity.Product;
import com.digitalstore.entity.ProductReview;
import com.digitalstore.entity.ProductVariant;
import com.digitalstore.service.CategoryService;
import com.digitalstore.service.ProductReviewService;
import com.digitalstore.service.ProductService;
import com.digitalstore.service.SeoJsonLdService;
import com.digitalstore.service.SeoService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.data.domain.PageImpl;
import org.springframework.security.web.csrf.DefaultCsrfToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;
import org.thymeleaf.spring6.view.ThymeleafViewResolver;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class StorefrontReviewsTemplateTest {

    private static final String BASE_URL = "https://remar.test";

    private MockMvc mockMvc;

    private CategoryService categoryService;
    private ProductService productService;
    private ProductReviewService reviewService;

    private Product product;
    private ProductVariant variant;

    @BeforeEach
    void setUp() {

        categoryService = mock(CategoryService.class);
        productService = mock(ProductService.class);
        reviewService = mock(ProductReviewService.class);

        Category category = new Category();

        category.setId(1L);
        category.setName("Нейросети");
        category.setSlug("ai");

        product = new Product();

        product.setId(1L);
        product.setName("ChatGPT");
        product.setSlug("chatgpt");
        product.setDescription("Подписка на ChatGPT");
        product.setActive(true);
        product.setPublished(true);
        product.setCategory(category);

        variant = new ProductVariant();

        variant.setId(10L);
        variant.setName("Plus");
        variant.setPrice(new BigDecimal("1990"));
        variant.setActive(true);

        ProductController productController =
                new ProductController(
                        productService,
                        reviewService,
                        new SeoService(BASE_URL),
                        mock(SeoJsonLdService.class)
                );

        HomeController homeController =
                new HomeController(
                        categoryService,
                        productService,
                        reviewService,
                        new SeoService(BASE_URL),
                        mock(SeoJsonLdService.class)
                );

        AdminReviewController adminReviewController =
                new AdminReviewController(reviewService);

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
                        homeController,
                        productController,
                        adminReviewController
                )
                .setViewResolvers(viewResolver)
                .build();
    }

    // ==========================================
    // КАТАЛОГ
    // ==========================================

    @Test
    void catalogCardShowsRatingAndReviewCount() throws Exception {

        when(categoryService.getAllCategories())
                .thenReturn(List.of(product.getCategory()));

        when(productService.getPublishedProducts())
                .thenReturn(List.of(product));

        when(productService.getMinimumPrice(1L))
                .thenReturn(new BigDecimal("1990"));

        when(reviewService.getSummaries(any()))
                .thenReturn(Map.of(
                        1L,
                        new ReviewSummary(3, 14)
                ));

        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString(
                                "data-review-summary"
                        )
                ))
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString(
                                "3 отзыва"
                        )
                ))
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString(
                                "4,7"
                        )
                ))
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString(
                                "review-stars"
                        )
                ));
    }

    // ==========================================
    // СТРАНИЦА ТОВАРА
    // ==========================================

    @Test
    void productPageRendersReviewsAndForm() throws Exception {

        ProductReview review = new ProductReview();

        review.setId(5L);
        review.setProduct(product);
        review.setRating(5);
        review.setText("быстро, спс");
        review.setVariantName("Plus");
        review.setCreatedAt(LocalDateTime.now().minusDays(14));

        when(productService.getProductBySlug("chatgpt"))
                .thenReturn(Optional.of(product));

        when(productService.getProductImages(1L))
                .thenReturn(List.of());

        when(productService.getActiveVariants(1L))
                .thenReturn(List.of(variant));

        when(reviewService.getProductReviews(1L))
                .thenReturn(List.of(review));

        when(reviewService.getSummary(1L))
                .thenReturn(new ReviewSummary(1, 5));

        mockMvc.perform(get("/product/chatgpt"))
                .andExpect(status().isOk())
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString(
                                "data-review-section"
                        )
                ))
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString(
                                "review-author-name"
                        )
                ))
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString(
                                "Пользователь"
                        )
                ))
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString(
                                "быстро, спс"
                        )
                ))
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString(
                                "Проверенный заказ"
                        )
                ))
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString(
                                review.getDateLabel()
                        )
                ))
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString(
                                "Оставить отзыв"
                        )
                ))
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString(
                                "product-reviews.js"
                        )
                ));
    }

    // ==========================================
    // ОТПРАВКА ОТЗЫВА
    // ==========================================

    @Test
    void submitsAnonymousReviewAndRedirects() throws Exception {

        when(productService.getProductBySlug("chatgpt"))
                .thenReturn(Optional.of(product));

        when(productService.getActiveVariants(1L))
                .thenReturn(List.of(variant));

        mockMvc.perform(post("/product/chatgpt/reviews")
                        .param("rating", "5")
                        .param("variantId", "10")
                        .param("text", "всё ок"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(
                        "/product/chatgpt#reviews"
                ))
                .andExpect(flash().attribute(
                        "reviewSuccess",
                        "Отзыв опубликован"
                ));

        verify(reviewService).addReview(
                eq(product),
                any(ReviewForm.class),
                anyList()
        );
    }

    @Test
    void ignoresSubmissionWhenHoneypotIsFilled() throws Exception {

        when(productService.getProductBySlug("chatgpt"))
                .thenReturn(Optional.of(product));

        mockMvc.perform(post("/product/chatgpt/reviews")
                        .param("rating", "5")
                        .param("variantId", "10")
                        .param("text", "спам")
                        .param("website", "spam.example"))
                .andExpect(status().is3xxRedirection());

        verify(reviewService, never()).addReview(
                any(),
                any(),
                anyList()
        );
    }

    @Test
    void showsValidationErrorFromService() throws Exception {

        when(productService.getProductBySlug("chatgpt"))
                .thenReturn(Optional.of(product));

        when(productService.getActiveVariants(1L))
                .thenReturn(List.of(variant));

        when(reviewService.addReview(
                any(),
                any(),
                anyList()
        )).thenThrow(new IllegalArgumentException(
                "Выбранный тариф недоступен"
        ));

        mockMvc.perform(post("/product/chatgpt/reviews")
                        .param("rating", "5")
                        .param("variantId", "10"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute(
                        "reviewError",
                        "Выбранный тариф недоступен"
                ));
    }

    // ==========================================
    // АДМИНКА
    // ==========================================

    @Test
    void reviewFormRendersCsrfToken() throws Exception {

        when(productService.getProductBySlug("chatgpt"))
                .thenReturn(Optional.of(product));

        when(productService.getProductImages(1L))
                .thenReturn(List.of());

        when(productService.getActiveVariants(1L))
                .thenReturn(List.of(variant));

        when(reviewService.getProductReviews(1L))
                .thenReturn(List.of());

        when(reviewService.getSummary(1L))
                .thenReturn(ReviewSummary.EMPTY);

        mockMvc.perform(get("/product/chatgpt")
                        .requestAttr(
                                "_csrf",
                                new DefaultCsrfToken(
                                        "X-CSRF-TOKEN",
                                        "_csrf",
                                        "test-token"
                                )
                        ))
                .andExpect(status().isOk())
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString(
                                "name=\"_csrf\""
                        )
                ))
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString(
                                "value=\"test-token\""
                        )
                ));
    }

    @Test
    void adminReviewsPageRendersSavedReviews() throws Exception {

        ProductReview review = new ProductReview();

        review.setId(5L);
        review.setProduct(product);
        review.setRating(4);
        review.setText("норм, но ждал дольше");
        review.setVariantName("Plus");
        review.setCreatedAt(LocalDateTime.now().minusDays(20));
        review.setPublished(false);

        ProductReview publishedReview = new ProductReview();

        publishedReview.setId(6L);
        publishedReview.setProduct(product);
        publishedReview.setRating(5);
        publishedReview.setText("Отличный сервис");
        publishedReview.setVariantName("Plus");
        publishedReview.setCreatedAt(LocalDateTime.now().minusDays(2));
        publishedReview.setPublished(true);

        when(reviewService.getAdminReviews(null, null, 0))
                .thenReturn(new PageImpl<>(
                        List.of(review, publishedReview)
                ));

        when(reviewService.getReviewProducts())
                .thenReturn(List.of(product));

        when(reviewService.countPublished()).thenReturn(1L);
        when(reviewService.countDrafts()).thenReturn(0L);

        mockMvc.perform(get("/admin/reviews"))
                .andExpect(status().isOk())
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString(
                                "Управление отзывами"
                        )
                ))
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString(
                                "Массовое создание"
                        )
                ))
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString(
                                "норм, но ждал дольше"
                        )
                ))
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString(
                                "Удалить"
                        )
                ))
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString(
                                "Опубликовать"
                        )
                ))
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString(
                                "Снять"
                        )
                ));
    }

    @Test
    void adminNewReviewShowsProductChooser() throws Exception {

        when(reviewService.getReviewProducts())
                .thenReturn(List.of(product));

        mockMvc.perform(get("/admin/reviews/new"))
                .andExpect(status().isOk())
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString(
                                "Выберите товар"
                        )
                ));
    }

    @Test
    void adminReviewFormRendersProductVariantAndDate() throws Exception {

        AdminReviewForm form = new AdminReviewForm();

        form.setProductId(1L);
        form.setRating(5);
        form.setVariantName("Plus");
        form.setText("Текст отзыва");
        form.setCreatedAt(LocalDateTime.now().minusDays(1));
        form.setPublished(true);

        when(reviewService.getReviewProducts())
                .thenReturn(List.of(product));
        when(reviewService.getProductForReview(1L))
                .thenReturn(product);
        when(reviewService.newAdminReviewForm(1L))
                .thenReturn(form);
        when(reviewService.getVariantNames(1L, "Plus"))
                .thenReturn(List.of("Plus"));

        mockMvc.perform(get("/admin/reviews/new")
                        .param("productId", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString(
                                "datetime-local"
                        )
                ))
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString(
                                "Опубликовать на сайте"
                        )
                ))
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString("Plus")
                ));
    }

    @Test
    void adminCreatesReviewWithDateFromForm() throws Exception {

        when(reviewService.getReviewProducts())
                .thenReturn(List.of(product));
        when(reviewService.getProductForReview(1L))
                .thenReturn(product);
        when(reviewService.getVariantNames(1L, "Plus"))
                .thenReturn(List.of("Plus"));

        mockMvc.perform(post("/admin/reviews")
                        .param("productId", "1")
                        .param("rating", "5")
                        .param("variantName", "Plus")
                        .param("text", "Отличный сервис")
                        .param("createdAt", "2026-11-29T10:00")
                        .param("published", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(
                        "/admin/reviews?productId=1"
                ));

        verify(reviewService).createAdminReview(
                any(AdminReviewForm.class)
        );
    }

    @Test
    void adminDeletesReviewAndRedirects() throws Exception {

        mockMvc.perform(post("/admin/reviews/5/delete"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/reviews"));

        verify(reviewService).deleteReview(5L);
    }
}
