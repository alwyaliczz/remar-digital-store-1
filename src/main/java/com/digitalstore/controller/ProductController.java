
package com.digitalstore.controller;

import com.digitalstore.dto.PageMeta;
import com.digitalstore.dto.ReviewForm;
import com.digitalstore.entity.Product;
import com.digitalstore.entity.ProductImage;
import com.digitalstore.entity.ProductVariant;
import com.digitalstore.service.HtmlSanitizer;
import com.digitalstore.service.ProductReviewService;
import com.digitalstore.service.ProductService;
import com.digitalstore.service.SeoJsonLdService;
import com.digitalstore.service.SeoService;

import jakarta.servlet.http.HttpSession;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.util.List;

@Controller
public class ProductController {

    // Не даём отправить второй отзыв сразу после первого
    private static final long REVIEW_COOLDOWN_MILLIS = 30_000L;

    private final ProductService productService;
    private final ProductReviewService reviewService;
    private final SeoService seoService;
    private final SeoJsonLdService jsonLdService;

    public ProductController(
            ProductService productService,
            ProductReviewService reviewService,
            SeoService seoService,
            SeoJsonLdService jsonLdService
    ) {
        this.productService = productService;
        this.reviewService = reviewService;
        this.seoService = seoService;
        this.jsonLdService = jsonLdService;
    }

    @GetMapping("/product/{slug}")
    public String productPage(
            @PathVariable String slug,
            Model model
    ) {

        Product product = productService.getProductBySlug(slug)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Товар не найден"
                ));

        // Черновики недоступны по прямой ссылке
        if (!Boolean.TRUE.equals(product.getPublished())) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Товар не найден"
            );
        }

        model.addAttribute("product", product);

        // Описание выводится как HTML, поэтому повторно
        // прогоняем его через санитайзер: в базе могли
        // остаться записи, сохранённые до его появления.
        model.addAttribute(
                "descriptionHtml",
                HtmlSanitizer.sanitize(product.getDescriptionContent())
        );

        // Галерея: главное фото первым
        List<ProductImage> galleryImages =
                productService.getProductImages(product.getId());

        model.addAttribute("galleryImages", galleryImages);

        // Показываем только активные тарифы
        List<ProductVariant> variants =
                productService.getActiveVariants(product.getId());

        model.addAttribute("variants", variants);

        // На витрине показываем только опубликованные отзывы.
        // Черновики доступны администратору в отдельной панели.
        model.addAttribute(
                "reviews",
                reviewService.getProductReviews(product.getId())
        );

        var reviewSummary = reviewService.getSummary(product.getId());

        model.addAttribute("reviewSummary", reviewSummary);

        // ==========================================
        // SEO И GEO
        // ==========================================

        PageMeta seo = seoService.product(
                product,
                mainImageUrl(product, galleryImages),
                true
        );

        model.addAttribute("seo", seo);

        // Основной URL товара для поисковых систем
        model.addAttribute("canonicalUrl", seo.canonicalUrl());

        model.addAttribute(
                "minimumPrice",
                minimumPrice(variants)
        );

        model.addAttribute(
                "productJsonLd",
                jsonLdService.product(
                        product,
                        variants,
                        galleryImages,
                        reviewSummary,
                        seo.canonicalUrl()
                )
        );

        model.addAttribute(
                "breadcrumbsJsonLd",
                jsonLdService.breadcrumbs(product, seo.canonicalUrl())
        );

        return "product";
    }

    // ==========================================
    // ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ
    // ==========================================

    /**
     * Главное фото: первое из галереи, иначе картинка товара.
     */
    static String mainImageUrl(
            Product product,
            List<ProductImage> galleryImages
    ) {

        if (galleryImages != null && !galleryImages.isEmpty()) {

            ProductImage first = galleryImages.get(0);

            if (first != null
                    && first.getUrl() != null
                    && !first.getUrl().isBlank()) {

                return first.getUrl();
            }
        }

        return product.getImageUrl();
    }

    static BigDecimal minimumPrice(List<ProductVariant> variants) {

        if (variants == null) {
            return null;
        }

        BigDecimal minimum = null;

        for (ProductVariant variant : variants) {

            if (variant == null
                    || variant.getPrice() == null
                    || !Boolean.TRUE.equals(variant.getActive())) {
                continue;
            }

            if (minimum == null
                    || variant.getPrice().compareTo(minimum) < 0) {
                minimum = variant.getPrice();
            }
        }

        return minimum;
    }

    // ==========================================
    // ДОБАВЛЕНИЕ АНОНИМНОГО ОТЗЫВА
    // ==========================================

    @PostMapping("/product/{slug}/reviews")
    public String addReview(
            @PathVariable String slug,
            @ModelAttribute ReviewForm form,
            HttpSession session,
            RedirectAttributes redirectAttributes
    ) {

        Product product = productService.getProductBySlug(slug)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Товар не найден"
                ));

        String redirectUrl = "redirect:/product/"
                + product.getSlug()
                + "#reviews";

        // Ловушка для ботов: поле скрыто от людей.
        // Боту показываем обычный ответ, но отзыв не сохраняем.
        if (form.getWebsite() != null
                && !form.getWebsite().isBlank()) {

            redirectAttributes.addFlashAttribute(
                    "reviewSuccess",
                    "Отзыв опубликован"
            );

            return redirectUrl;
        }

        String throttleKey = "review.last." + product.getId();

        Object lastReviewAt = session.getAttribute(throttleKey);

        if (lastReviewAt instanceof Long last
                && System.currentTimeMillis() - last
                        < REVIEW_COOLDOWN_MILLIS) {

            redirectAttributes.addFlashAttribute(
                    "reviewError",
                    "Отзыв уже отправлен. Попробуйте через минуту."
            );

            return redirectUrl;
        }

        List<ProductVariant> variants =
                productService.getActiveVariants(product.getId());

        try {

            reviewService.addReview(product, form, variants);

        } catch (IllegalArgumentException exception) {

            redirectAttributes.addFlashAttribute(
                    "reviewError",
                    exception.getMessage()
            );

            return redirectUrl;
        }

        session.setAttribute(
                throttleKey,
                System.currentTimeMillis()
        );

        redirectAttributes.addFlashAttribute(
                "reviewSuccess",
                "Отзыв опубликован"
        );

        return redirectUrl;
    }
}
