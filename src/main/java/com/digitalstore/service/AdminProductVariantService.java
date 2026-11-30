
package com.digitalstore.service;

import com.digitalstore.dto.ProductVariantForm;
import com.digitalstore.entity.Product;
import com.digitalstore.entity.ProductVariant;
import com.digitalstore.repository.ProductRepository;
import com.digitalstore.repository.ProductVariantRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class AdminProductVariantService {

    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;

    public AdminProductVariantService(
            ProductRepository productRepository,
            ProductVariantRepository variantRepository
    ) {
        this.productRepository = productRepository;
        this.variantRepository = variantRepository;
    }

    // Получить все тарифы товара
    @Transactional(readOnly = true)
    public List<ProductVariant> getVariants(Long productId) {

        getProduct(productId);

        return variantRepository
                .findByProductIdOrderByIdAsc(productId);
    }

    // Создать новый тариф
    @Transactional
    public void createVariant(
            Long productId,
            ProductVariantForm form
    ) {
        Product product = getProduct(productId);

        ProductVariant variant = new ProductVariant();

        variant.setProduct(product);
        variant.setName(form.getName().trim());
        variant.setPrice(form.getPrice());
        variant.setActive(Boolean.TRUE.equals(form.getActive()));

        variantRepository.save(variant);
    }

    // Получить данные тарифа для редактирования
    @Transactional(readOnly = true)
    public ProductVariantForm getVariantForm(
            Long productId,
            Long variantId
    ) {
        ProductVariant variant =
                getVariant(productId, variantId);

        ProductVariantForm form = new ProductVariantForm();

        form.setName(variant.getName());
        form.setPrice(variant.getPrice());
        form.setActive(variant.getActive());

        return form;
    }

    // Обновить тариф
    @Transactional
    public void updateVariant(
            Long productId,
            Long variantId,
            ProductVariantForm form
    ) {
        ProductVariant variant =
                getVariant(productId, variantId);

        variant.setName(form.getName().trim());
        variant.setPrice(form.getPrice());
        variant.setActive(Boolean.TRUE.equals(form.getActive()));
    }

    // Отключить тариф вместо физического удаления
    @Transactional
    public void disableVariant(
            Long productId,
            Long variantId
    ) {
        ProductVariant variant =
                getVariant(productId, variantId);

        variant.setActive(false);
    }

    // Повторное включение отключённого тарифа
    @Transactional
    public void enableVariant(
            Long productId,
            Long variantId
    ) {
        ProductVariant variant =
                getVariant(productId, variantId);

        variant.setActive(true);
    }

    // Проверить существование товара
    private Product getProduct(Long productId) {

        return productRepository.findById(productId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Товар не найден"
                ));
    }

    // Проверить принадлежность тарифа товару
    private ProductVariant getVariant(
            Long productId,
            Long variantId
    ) {
        ProductVariant variant = variantRepository
                .findByIdWithProduct(variantId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Тариф не найден"
                ));

        if (!variant.getProduct().getId().equals(productId)) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Тариф не принадлежит указанному товару"
            );
        }

        return variant;
    }
}
