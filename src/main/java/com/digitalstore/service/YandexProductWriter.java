
package com.digitalstore.service;

import com.digitalstore.entity.Category;
import com.digitalstore.entity.Product;
import com.digitalstore.entity.ProductImage;
import com.digitalstore.entity.ProductVariant;
import com.digitalstore.repository.CategoryRepository;
import com.digitalstore.repository.ProductRepository;
import com.digitalstore.repository.ProductVariantRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Сохранение импортированной карточки в одном
 * транзакционном блоке: товар, галерея и тарифы.
 *
 * <p>Одна карточка может собрать несколько строк выгрузки:
 * «iMazing на 1 год», «iMazing на 5 устройств» и т. п.
 * становятся тарифами одного товара. Повторный импорт
 * не создаёт вторую карточку, а дополняет существующую
 * новыми тарифами и обновляет цены.</p>
 */
@Service
public class YandexProductWriter {

    private static final String DEFAULT_VARIANT_NAME = "Стандарт";

    private static final int NAME_LENGTH = 255;

    private static final int VARIANT_NAME_LENGTH = 100;

    private static final int SHORT_DESCRIPTION_LENGTH = 2000;

    private static final int SEO_TITLE_LENGTH = 255;

    private static final int SEO_DESCRIPTION_LENGTH = 500;

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final ProductVariantRepository variantRepository;

    public YandexProductWriter(
            ProductRepository productRepository,
            CategoryRepository categoryRepository,
            ProductVariantRepository variantRepository
    ) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.variantRepository = variantRepository;
    }

    /**
     * Тариф импортируемой карточки.
     */
    public record ImportedVariant(
            String name,
            BigDecimal price
    ) {
    }

    /**
     * Подготовленная к сохранению карточка.
     */
    public record ImportedProduct(
            Long categoryId,
            String name,
            String slug,
            String description,
            String descriptionContent,
            String seoTitle,
            String seoDescription,
            List<String> imageUrls,
            List<ImportedVariant> variants,
            boolean publish
    ) {
    }

    /**
     * Что изменилось в существующей карточке.
     */
    public record AppendResult(
            int added,
            int priceUpdated
    ) {

        public boolean hasChanges() {
            return added > 0 || priceUpdated > 0;
        }
    }

    @Transactional
    public Product save(ImportedProduct imported) {

        Category category = categoryRepository
                .findById(imported.categoryId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Категория не найдена"
                ));

        Product product = new Product();

        product.setName(truncate(imported.name(), NAME_LENGTH));
        product.setSlug(truncate(imported.slug(), NAME_LENGTH));
        product.setDescription(
                truncate(
                        imported.description(),
                        SHORT_DESCRIPTION_LENGTH
                )
        );
        product.setDescriptionContent(imported.descriptionContent());
        product.setSeoTitle(
                truncate(imported.seoTitle(), SEO_TITLE_LENGTH)
        );
        product.setSeoDescription(
                truncate(
                        imported.seoDescription(),
                        SEO_DESCRIPTION_LENGTH
                )
        );
        product.setCategory(category);

        List<String> imageUrls = new ArrayList<>(
                imported.imageUrls() == null
                        ? List.of()
                        : imported.imageUrls()
        );

        for (int index = 0; index < imageUrls.size(); index++) {
            product.getImages().add(
                    new ProductImage(product, imageUrls.get(index), index)
            );
        }

        product.setImageUrl(
                imageUrls.isEmpty() ? null : imageUrls.get(0)
        );

        product.setPublished(imported.publish());
        product.setActive(imported.publish());

        Product saved = productRepository.save(product);

        Map<String, Boolean> used = new HashMap<>();

        for (ImportedVariant importedVariant : variantsOf(imported)) {

            if (importedVariant.price() == null) {
                continue;
            }

            String name = variantName(importedVariant.name());

            if (used.putIfAbsent(
                    ProductNameKey.of(name),
                    Boolean.TRUE
            ) != null) {
                continue;
            }

            ProductVariant variant = new ProductVariant();

            variant.setProduct(saved);
            variant.setName(name);
            variant.setPrice(importedVariant.price());
            variant.setActive(true);

            variantRepository.save(variant);
        }

        return saved;
    }

    /**
     * Дополняет существующую карточку тарифами из выгрузки:
     * новые условия добавляются, изменившиеся цены обновляются.
     * Повторный импорт той же выгрузки ничего не меняет.
     */
    @Transactional
    public AppendResult append(
            Long productId,
            List<ImportedVariant> variants
    ) {

        Product product = productRepository
                .findById(productId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Товар не найден"
                ));

        Map<String, ProductVariant> existing = new HashMap<>();

        for (ProductVariant variant
                : variantRepository.findByProductIdOrderByIdAsc(productId)) {

            existing.putIfAbsent(
                    ProductNameKey.of(variant.getName()),
                    variant
            );
        }

        int added = 0;
        int priceUpdated = 0;

        for (ImportedVariant imported
                : variants == null ? List.<ImportedVariant>of() : variants) {

            if (imported.price() == null) {
                continue;
            }

            String name = variantName(imported.name());

            ProductVariant variant = existing.get(
                    ProductNameKey.of(name)
            );

            if (variant == null) {

                ProductVariant created = new ProductVariant();

                created.setProduct(product);
                created.setName(name);
                created.setPrice(imported.price());
                created.setActive(true);

                existing.put(
                        ProductNameKey.of(name),
                        variantRepository.save(created)
                );

                added++;

                continue;
            }

            if (variant.getPrice() == null
                    || variant.getPrice().compareTo(imported.price()) != 0) {

                variant.setPrice(imported.price());
                priceUpdated++;
            }

            if (Boolean.FALSE.equals(variant.getActive())) {
                variant.setActive(true);
            }
        }

        return new AppendResult(added, priceUpdated);
    }

    private static List<ImportedVariant> variantsOf(
            ImportedProduct imported
    ) {

        if (imported.variants() == null || imported.variants().isEmpty()) {
            return List.of(new ImportedVariant(DEFAULT_VARIANT_NAME, null));
        }

        return imported.variants();
    }

    private static String variantName(String value) {

        String name = truncate(value, VARIANT_NAME_LENGTH);

        return name == null || name.isBlank()
                ? DEFAULT_VARIANT_NAME
                : name;
    }

    private static String truncate(String value, int maxLength) {

        if (value == null || value.length() <= maxLength) {
            return value;
        }

        return value.substring(0, maxLength - 1).trim() + "…";
    }
}
