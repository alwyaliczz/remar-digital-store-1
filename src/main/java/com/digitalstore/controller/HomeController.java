
package com.digitalstore.controller;

import com.digitalstore.dto.ReviewSummary;
import com.digitalstore.entity.Category;
import com.digitalstore.entity.Product;
import com.digitalstore.service.CategoryService;
import com.digitalstore.service.ProductReviewService;
import com.digitalstore.service.ProductService;
import com.digitalstore.service.SeoJsonLdService;
import com.digitalstore.service.SeoService;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Controller
public class HomeController {

    // Сколько карточек отдавать в разметку ItemList:
    // полный каталог раздувает HTML без пользы для поиска.
    private static final int ITEM_LIST_LIMIT = 20;

    private final CategoryService categoryService;
    private final ProductService productService;
    private final ProductReviewService reviewService;
    private final SeoService seoService;
    private final SeoJsonLdService jsonLdService;

    public HomeController(
            CategoryService categoryService,
            ProductService productService,
            ProductReviewService reviewService,
            SeoService seoService,
            SeoJsonLdService jsonLdService
    ) {
        this.categoryService = categoryService;
        this.productService = productService;
        this.reviewService = reviewService;
        this.seoService = seoService;
        this.jsonLdService = jsonLdService;
    }

    @GetMapping("/")
    public String index(
            @RequestParam(
                    name = "category",
                    required = false
            ) String categorySlug,

            @RequestParam(
                    name = "q",
                    required = false,
                    defaultValue = ""
            ) String query,

            Model model
    ) {

        Category selectedCategory = null;

        // Определяем выбранную категорию
        if (categorySlug != null && !categorySlug.isBlank()) {

            selectedCategory =
                    categoryService.getCategoryBySlug(categorySlug);
        }

        // Ограничиваем длину поискового запроса
        String searchQuery = query.trim();

        if (searchQuery.length() > 100) {
            searchQuery = searchQuery.substring(0, 100);
        }

        Long categoryId = selectedCategory == null
                ? null
                : selectedCategory.getId();

        List<Product> products;

        // Если есть поисковый запрос
        if (!searchQuery.isBlank()) {

            products = productService.searchProducts(
                    searchQuery,
                    categoryId
            );

        } else if (categoryId != null) {

            products = productService.getProductsByCategory(
                    categoryId
            );

        } else {

            products = productService.getPublishedProducts();
        }

        // Минимальные цены
        Map<Long, BigDecimal> minimumPrices = new HashMap<>();

        for (Product product : products) {

            minimumPrices.put(
                    product.getId(),
                    productService.getMinimumPrice(product.getId())
            );
        }

        // «Хит продаж» показываем только на главной:
        // без выбранной категории и без поискового запроса.
        List<Product> bestsellerProducts =
                categoryId == null && searchQuery.isBlank()
                        ? productService.getBestsellerProducts()
                        : List.of();

        Map<Long, BigDecimal> bestsellerMinimumPrices = new HashMap<>();

        for (Product product : bestsellerProducts) {

            bestsellerMinimumPrices.put(
                    product.getId(),
                    productService.getMinimumPrice(product.getId())
            );
        }

        Map<Long, ReviewSummary> bestsellerReviewSummaries =
                bestsellerProducts.isEmpty()
                        ? Map.of()
                        : reviewService.getSummaries(
                                bestsellerProducts.stream()
                                        .map(Product::getId)
                                        .toList()
                        );

        // Сводка опубликованных отзывов по всем карточкам
        // одним запросом.
        Map<Long, ReviewSummary> reviewSummaries =
                reviewService.getSummaries(
                        products.stream()
                                .map(Product::getId)
                                .toList()
                );

        model.addAttribute(
                "categories",
                categoryService.getAllCategories()
        );

        model.addAttribute("products", products);
        model.addAttribute("minimumPrices", minimumPrices);
        model.addAttribute("reviewSummaries", reviewSummaries);
        model.addAttribute("bestsellerProducts", bestsellerProducts);
        model.addAttribute(
                "bestsellerMinimumPrices",
                bestsellerMinimumPrices
        );
        model.addAttribute(
                "bestsellerReviewSummaries",
                bestsellerReviewSummaries
        );
        model.addAttribute("selectedCategory", selectedCategory);
        model.addAttribute("searchQuery", searchQuery);

        // ==========================================
        // SEO И GEO
        // ==========================================

        model.addAttribute(
                "seo",
                seoService.home(selectedCategory, searchQuery)
        );

        model.addAttribute(
                "organizationJsonLd",
                jsonLdService.organization()
        );

        model.addAttribute(
                "websiteJsonLd",
                jsonLdService.website()
        );

        // Страница поиска закрыта от индексации, поэтому
        // список товаров в разметку не отдаём.
        if (searchQuery.isBlank()) {

            int limit = Math.min(products.size(), ITEM_LIST_LIMIT);

            model.addAttribute(
                    "itemListJsonLd",
                    jsonLdService.itemList(
                            products.subList(0, limit),
                            minimumPrices
                    )
            );
        }

        return "index";
    }
}
