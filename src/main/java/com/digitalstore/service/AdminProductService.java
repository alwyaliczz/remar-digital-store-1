
package com.digitalstore.service;

import com.digitalstore.dto.ProductForm;
import com.digitalstore.entity.Category;
import com.digitalstore.entity.Product;
import com.digitalstore.repository.CategoryRepository;
import com.digitalstore.repository.ProductRepository;
import com.digitalstore.repository.ProductVariantRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AdminProductService {

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final ProductVariantRepository variantRepository;

    public AdminProductService(
            ProductRepository productRepository,
            CategoryRepository categoryRepository,
            ProductVariantRepository variantRepository
    ) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.variantRepository = variantRepository;
    }

    // ==========================================
    // СОЗДАНИЕ ТОВАРА
    // ==========================================

    @Transactional
    public Product createProduct(ProductForm form) {

        Category category = categoryRepository
                .findById(form.getCategoryId())
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Категория не найдена"
                        )
                );

        Product product = new Product();

        product.setName(form.getName().trim());
        product.setSlug(form.getSlug().trim());
        product.setDescription(form.getDescription());
        product.setDescriptionContent(form.getDescriptionContent());
        product.setCategory(category);

        // SEO
        product.setSeoTitle(form.getSeoTitle());
        product.setSeoDescription(form.getSeoDescription());

        // Новый товар создаётся как черновик.
        // Черновик не отображается в каталоге
        // и недоступен для покупки.

        product.setPublished(false);
        product.setActive(false);

        return productRepository.save(product);
    }

    // ==========================================
    // ПОЛУЧЕНИЕ ТОВАРА ДЛЯ РЕДАКТИРОВАНИЯ
    // ==========================================

    @Transactional(readOnly = true)
    public ProductForm getProductForm(Long id) {

        Product product = getProduct(id);

        ProductForm form = new ProductForm();

        form.setName(product.getName());
        form.setSlug(product.getSlug());
        form.setDescription(product.getDescription());
        form.setDescriptionContent(product.getDescriptionContent());
        form.setCategoryId(product.getCategory().getId());

        // SEO
        form.setSeoTitle(product.getSeoTitle());
        form.setSeoDescription(product.getSeoDescription());

        return form;
    }

    // ==========================================
    // ОБНОВЛЕНИЕ ТОВАРА
    // ==========================================

    @Transactional
    public void updateProduct(
            Long id,
            ProductForm form,
            String imageUrl
    ) {

        Product product = getProduct(id);

        Category category = categoryRepository
                .findById(form.getCategoryId())
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Категория не найдена"
                        )
                );

        // Обновляем изображение только тогда,
        // когда загружено новое.

        if (imageUrl != null) {
            product.setImageUrl(imageUrl);
        }

        product.setName(form.getName().trim());
        product.setSlug(form.getSlug().trim());
        product.setDescription(form.getDescription());
        product.setDescriptionContent(form.getDescriptionContent());
        product.setCategory(category);

        // SEO
        product.setSeoTitle(form.getSeoTitle());
        product.setSeoDescription(form.getSeoDescription());

        // Редактирование товара не изменяет
        // его статус публикации.

        // published и active остаются
        // в текущем состоянии.
    }

    // ==========================================
    // ПУБЛИКАЦИЯ ТОВАРА
    // ==========================================

    @Transactional
    public void publishProduct(Long id) {

        Product product = getProduct(id);

        // Проверяем название товара.

        if (product.getName() == null
                || product.getName().isBlank()) {

            throw new IllegalStateException(
                    "Нельзя опубликовать товар без названия"
            );
        }

        // Проверяем изображение.

        if (product.getImageUrl() == null
                || product.getImageUrl().isBlank()) {

            throw new IllegalStateException(
                    "Для публикации необходимо загрузить изображение"
            );
        }

        // Проверяем описание.

        if (product.getDescriptionContent() == null
                || product.getDescriptionContent().isBlank()) {

            throw new IllegalStateException(
                    "Для публикации необходимо заполнить описание"
            );
        }

        // Для публикации нужен хотя бы
        // один активный тариф.

        boolean hasActiveVariants = !variantRepository
                .findByProductIdAndActiveTrue(id)
                .isEmpty();

        if (!hasActiveVariants) {

            throw new IllegalStateException(
                    "Для публикации нужен хотя бы один активный тариф"
            );
        }

        // Публикация автоматически включает продажи.
        // Поле active пока сохраняем для совместимости.

        product.setPublished(true);
        product.setActive(true);
    }

    // ==========================================
    // СНЯТИЕ С ПУБЛИКАЦИИ
    // ==========================================

    @Transactional
    public void unpublishProduct(Long id) {

        Product product = getProduct(id);

        // Снимаем товар с публикации.
        // Продажи автоматически отключаются.

        product.setPublished(false);
        product.setActive(false);
    }

    // ==========================================
    // ОБЩИЙ МЕТОД ПОЛУЧЕНИЯ ТОВАРА
    // ==========================================

    private Product getProduct(Long id) {

        return productRepository.findById(id)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Товар не найден"
                        )
                );
    }
}
