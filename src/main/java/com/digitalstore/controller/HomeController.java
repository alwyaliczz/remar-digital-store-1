
package com.digitalstore.controller;

import com.digitalstore.dto.ReviewSummary;
import com.digitalstore.entity.Category;
import com.digitalstore.entity.Product;
import com.digitalstore.service.CategoryService;
import com.digitalstore.service.ProductReviewService;
import com.digitalstore.service.ProductService;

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

    private final CategoryService categoryService;
    private final ProductService productService;
    private final ProductReviewService reviewService;

    public HomeController(
            CategoryService categoryService,
            ProductService productService,
            ProductReviewService reviewService
    ) {
        this.categoryService = categoryService;
        this.productService = productService;
        this.reviewService = reviewService;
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

        return "index";
    }
}
