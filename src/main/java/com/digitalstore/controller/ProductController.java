
package com.digitalstore.controller;

import com.digitalstore.entity.Product;
import com.digitalstore.service.ProductService;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;

@Controller
public class ProductController {

    private final ProductService productService;
    private final String baseUrl;

    public ProductController(
            ProductService productService,
            @Value("${app.site.base-url}") String baseUrl
    ) {
        this.productService = productService;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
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

        // Показываем только активные тарифы
        model.addAttribute(
                "variants",
                productService.getActiveVariants(product.getId())
        );

        // Основной URL товара для поисковых систем
        String canonicalUrl = baseUrl
                + "/product/"
                + product.getSlug();

        model.addAttribute("canonicalUrl", canonicalUrl);

        return "product";
    }
}
