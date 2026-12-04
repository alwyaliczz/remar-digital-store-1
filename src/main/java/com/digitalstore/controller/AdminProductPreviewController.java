
package com.digitalstore.controller;

import com.digitalstore.entity.Product;
import com.digitalstore.repository.ProductImageRepository;
import com.digitalstore.repository.ProductRepository;
import com.digitalstore.repository.ProductVariantRepository;
import com.digitalstore.service.HtmlSanitizer;
import com.digitalstore.service.SeoService;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.server.ResponseStatusException;

@Controller
@RequestMapping("/admin/products")
public class AdminProductPreviewController {

    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final ProductImageRepository imageRepository;
    private final SeoService seoService;

    public AdminProductPreviewController(
            ProductRepository productRepository,
            ProductVariantRepository variantRepository,
            ProductImageRepository imageRepository,
            SeoService seoService
    ) {
        this.productRepository = productRepository;
        this.variantRepository = variantRepository;
        this.imageRepository = imageRepository;
        this.seoService = seoService;
    }

    @GetMapping("/{id}/preview")
    public String previewProduct(
            @PathVariable Long id,
            Model model
    ) {

        // Получаем товар независимо от публикации
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Товар не найден"
                ));

        // Получаем активные тарифы
        var variants = variantRepository
                .findByProductIdAndActiveTrue(id);

        model.addAttribute("product", product);
        model.addAttribute("variants", variants);

        model.addAttribute(
                "descriptionHtml",
                HtmlSanitizer.sanitize(product.getDescriptionContent())
        );

        // Галерея: главное фото первым
        var galleryImages = imageRepository
                .findByProductIdOrderBySortOrderAscIdAsc(id);

        model.addAttribute("galleryImages", galleryImages);

        // Отмечаем, что это административный предпросмотр
        model.addAttribute("previewMode", true);
        model.addAttribute("noindex", true);

        // Предпросмотр закрыт от индексации: noindex, nofollow
        model.addAttribute(
                "seo",
                seoService.product(
                        product,
                        ProductController.mainImageUrl(
                                product,
                                galleryImages
                        ),
                        false
                )
        );

        // Используем существующий шаблон
        return "product";
    }
}
