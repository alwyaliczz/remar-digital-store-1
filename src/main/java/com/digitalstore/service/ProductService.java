
package com.digitalstore.service;

import com.digitalstore.entity.Product;
import com.digitalstore.entity.ProductImage;
import com.digitalstore.entity.ProductVariant;
import com.digitalstore.repository.ProductImageRepository;
import com.digitalstore.repository.ProductRepository;
import com.digitalstore.repository.ProductVariantRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Service
@Transactional(readOnly = true)
public class ProductService {

    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final ProductImageRepository imageRepository;

    public ProductService(
            ProductRepository productRepository,
            ProductVariantRepository variantRepository,
            ProductImageRepository imageRepository
    ) {
        this.productRepository = productRepository;
        this.variantRepository = variantRepository;
        this.imageRepository = imageRepository;
    }

    // ==========================================
    // ОПУБЛИКОВАННЫЕ ТОВАРЫ
    // ==========================================

    public List<Product> getPublishedProducts() {
        return productRepository.findByPublishedTrue();
    }

    // ==========================================
    // ХИТЫ ПРОДАЖ
    // ==========================================

    /**
     * Ручная подборка «Хит продаж» в заданном администратором порядке.
     */
    public List<Product> getBestsellerProducts() {
        return productRepository.findBestsellerProducts();
    }

    // ==========================================
    // ТОВАРЫ КАТЕГОРИИ
    // ==========================================

    public List<Product> getProductsByCategory(Long categoryId) {
        return productRepository
                .findByCategoryIdAndPublishedTrue(categoryId);
    }

    // ==========================================
    // ПОИСК В КАТАЛОГЕ
    // ==========================================

    public List<Product> searchProducts(
            String query,
            Long categoryId
    ) {

        String normalizedQuery = query == null
                ? ""
                : query.trim().toLowerCase(Locale.ROOT);

        // Экранируем специальные символы LIKE
        String escapedQuery = normalizedQuery
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");

        String pattern = "%" + escapedQuery + "%";

        if (categoryId != null) {

            return productRepository
                    .searchPublishedProductsByCategory(
                            categoryId,
                            pattern
                    );
        }

        return productRepository
                .searchPublishedProducts(pattern);
    }

    // ==========================================
    // ПОИСК ТОВАРА ПО SLUG
    // ==========================================

    public Optional<Product> getProductBySlug(String slug) {
        return productRepository
                .findBySlugAndPublishedTrue(slug);
    }

    // ==========================================
    // АКТИВНЫЕ ТАРИФЫ
    // ==========================================

    public List<ProductVariant> getActiveVariants(Long productId) {
        return variantRepository
                .findByProductIdAndActiveTrue(productId);
    }

    // ==========================================
    // ГАЛЕРЕЯ ТОВАРА
    // ==========================================

    public List<ProductImage> getProductImages(Long productId) {
        return imageRepository
                .findByProductIdOrderBySortOrderAscIdAsc(productId);
    }

    // ==========================================
    // МИНИМАЛЬНАЯ ЦЕНА
    // ==========================================

    public BigDecimal getMinimumPrice(Long productId) {

        return getActiveVariants(productId)
                .stream()
                .map(ProductVariant::getPrice)
                .min(BigDecimal::compareTo)
                .orElse(null);
    }
}
