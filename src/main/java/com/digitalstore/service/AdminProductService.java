
package com.digitalstore.service;

import com.digitalstore.dto.AdminProductListItem;
import com.digitalstore.dto.ProductForm;
import com.digitalstore.entity.Category;
import com.digitalstore.entity.Product;
import com.digitalstore.entity.ProductImage;
import com.digitalstore.repository.CategoryRepository;
import com.digitalstore.repository.ProductImageRepository;
import com.digitalstore.repository.ProductRepository;
import com.digitalstore.repository.ProductVariantRepository;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class AdminProductService {

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final ProductVariantRepository variantRepository;
    private final ProductImageRepository productImageRepository;

    public AdminProductService(
            ProductRepository productRepository,
            CategoryRepository categoryRepository,
            ProductVariantRepository variantRepository,
            ProductImageRepository productImageRepository
    ) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.variantRepository = variantRepository;
        this.productImageRepository = productImageRepository;
    }

    // ==========================================
    // СПИСОК ТОВАРОВ ДЛЯ АДМИНИСТРАТОРА
    // ==========================================

    /**
     * Список товаров с категорией и статистикой тарифов.
     *
     * <p>Выполняет два запроса независимо от количества товаров:
     * выборку товаров и агрегат по тарифам.</p>
     */
    @Transactional(readOnly = true)
    public List<AdminProductListItem> getProductList(
            String search,
            Long categoryId
    ) {

        boolean hasSearch = search != null && !search.isBlank();

        List<Product> products;

        if (hasSearch && categoryId != null) {

            products = productRepository
                    .searchAdminProductsByCategory(
                            categoryId,
                            toLikePattern(search)
                    );

        } else if (hasSearch) {

            products = productRepository
                    .searchAdminProducts(toLikePattern(search));

        } else if (categoryId != null) {

            products = productRepository
                    .findByCategoryIdOrderByIdDesc(categoryId);

        } else {

            products = productRepository.findAllByOrderByIdDesc();
        }

        if (products.isEmpty()) {
            return List.of();
        }

        List<Long> productIds = products.stream()
                .map(Product::getId)
                .toList();

        Map<Long, ProductVariantRepository.VariantStats> stats =
                variantRepository.findStatsByProductIds(productIds)
                        .stream()
                        .collect(Collectors.toMap(
                                ProductVariantRepository
                                        .VariantStats::getProductId,
                                Function.identity()
                        ));

        List<AdminProductListItem> items =
                new ArrayList<>(products.size());

        for (Product product : products) {

            ProductVariantRepository.VariantStats productStats =
                    stats.get(product.getId());

            items.add(new AdminProductListItem(
                    product.getId(),
                    product.getName(),
                    product.getSlug(),
                    Boolean.TRUE.equals(product.getPublished()),
                    product.getImageUrl(),
                    product.getCategory() != null
                            ? product.getCategory().getName()
                            : null,
                    productStats != null
                            ? productStats.getTotalCount().intValue()
                            : 0,
                    productStats != null
                            ? productStats.getActiveCount().intValue()
                            : 0,
                    productStats != null
                            ? productStats.getMinActivePrice()
                            : null,
                    Boolean.TRUE.equals(product.getBestseller()),
                    product.getBestsellerOrder() != null
                            ? product.getBestsellerOrder()
                            : 10
            ));
        }

        return items;
    }

    // ==========================================
    // СОЗДАНИЕ ТОВАРА
    // ==========================================

    @Transactional
    public Product createProduct(
            ProductForm form,
            List<String> imageUrls
    ) {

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
        product.setDescriptionContent(
                HtmlSanitizer.sanitize(form.getDescriptionContent())
        );
        product.setCategory(category);

        // SEO
        product.setSeoTitle(form.getSeoTitle());
        product.setSeoDescription(form.getSeoDescription());

        // Ручная подборка «Хит продаж»
        applyBestsellerFields(product, form);

        appendImages(product, imageUrls);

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

        // Ручная подборка «Хит продаж»
        form.setBestseller(Boolean.TRUE.equals(product.getBestseller()));
        form.setBestsellerOrder(
                product.getBestsellerOrder() != null
                        ? product.getBestsellerOrder()
                        : 10
        );

        return form;
    }

    // ==========================================
    // ОБНОВЛЕНИЕ ТОВАРА
    // ==========================================

    @Transactional
    public void updateProduct(
            Long id,
            ProductForm form,
            List<String> newImageUrls,
            List<Long> removeImageIds,
            String newMainImageUrl
    ) {

        Product product = getProduct(id);

        Category category = categoryRepository
                .findById(form.getCategoryId())
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Категория не найдена"
                        )
                );

        // Удаляем отмеченные изображения галереи.
        // Файлы удаляет контроллер после сохранения,
        // чтобы не оставить товар без картинки при откате.

        if (removeImageIds != null && !removeImageIds.isEmpty()) {

            product.getImages().removeIf(image ->
                    image.getId() != null
                            && removeImageIds.contains(image.getId())
            );
        }

        // Главное изображение, загруженное через
        // одиночное поле формы: заменяет текущее.

        if (newMainImageUrl != null) {

            if (!product.getImages().isEmpty()) {
                product.getImages().remove(0);
            }

            product.getImages().add(
                    0,
                    new ProductImage(product, newMainImageUrl, 0)
            );
        }

        appendImages(product, newImageUrls);

        product.setName(form.getName().trim());
        product.setSlug(form.getSlug().trim());
        product.setDescription(form.getDescription());
        product.setDescriptionContent(
                HtmlSanitizer.sanitize(form.getDescriptionContent())
        );
        product.setCategory(category);

        // SEO
        product.setSeoTitle(form.getSeoTitle());
        product.setSeoDescription(form.getSeoDescription());

        // Ручная подборка «Хит продаж»
        applyBestsellerFields(product, form);

        // Редактирование товара не изменяет
        // его статус публикации.

        // published и active остаются
        // в текущем состоянии.
    }

    // ==========================================
    // ХИТЫ ПРОДАЖ
    // ==========================================

    /**
     * Переносит настройки подборки из формы в товар.
     * Порядок сохраняется, даже если товар временно исключён
     * из подборки: так его проще вернуть на прежнее место.
     */
    private void applyBestsellerFields(
            Product product,
            ProductForm form
    ) {

        product.setBestseller(Boolean.TRUE.equals(form.getBestseller()));

        if (form.getBestsellerOrder() != null) {
            product.setBestsellerOrder(form.getBestsellerOrder());
        } else if (product.getBestsellerOrder() == null) {
            product.setBestsellerOrder(10);
        }
    }

    // ==========================================
    // ГАЛЕРЕЯ ТОВАРА
    // ==========================================

    /**
     * Изображения товара в порядке отображения.
     */
    @Transactional(readOnly = true)
    public List<ProductImage> getProductImages(Long productId) {
        return productImageRepository
                .findByProductIdOrderBySortOrderAscIdAsc(productId);
    }

    /**
     * Делает изображение главным (первым в галерее).
     */
    @Transactional
    public void makeMainImage(Long productId, Long imageId) {

        Product product = getProduct(productId);

        ProductImage selected = productImageRepository
                .findByIdAndProductId(imageId, productId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Изображение не найдено"
                ));

        List<ProductImage> images = product.getImages();

        if (!images.remove(selected)) {
            return;
        }

        images.add(0, selected);

        renumberImages(product);
    }

    /**
     * Удаляет изображение из галереи.
     *
     * @return URL удалённого файла для очистки хранилища
     */
    @Transactional
    public String deleteImage(Long productId, Long imageId) {

        Product product = getProduct(productId);

        ProductImage image = productImageRepository
                .findByIdAndProductId(imageId, productId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Изображение не найдено"
                ));

        String url = image.getUrl();

        product.getImages().remove(image);

        renumberImages(product);

        return url;
    }

    /**
     * Добавляет изображения в конец галереи
     * и обновляет главное изображение товара.
     */
    private void appendImages(Product product, List<String> urls) {

        if (urls == null || urls.isEmpty()) {
            if (product.getImages().isEmpty()) {
                product.setImageUrl(null);
            }
            return;
        }

        int nextOrder = product.getImages().stream()
                .map(ProductImage::getSortOrder)
                .filter(order -> order != null)
                .max(Integer::compareTo)
                .orElse(-1) + 1;

        for (String url : urls) {

            if (url == null || url.isBlank()) {
                continue;
            }

            product.getImages().add(
                    new ProductImage(product, url, nextOrder++)
            );
        }

        renumberImages(product);
    }

    private void renumberImages(Product product) {

        int order = 0;

        for (ProductImage image : product.getImages()) {
            image.setSortOrder(order++);
        }

        // Главное изображение дублируется в products.image_url:
        // его используют карточки каталога и превью в админке.

        product.setImageUrl(
                product.getImages().isEmpty()
                        ? null
                        : product.getImages().get(0).getUrl()
        );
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

    // ==========================================
    // ПОИСК ПО НАЗВАНИЮ И SLUG
    // ==========================================

    /**
     * Шаблон LIKE с экранированием служебных символов.
     * Символ "!" выбран как escape-символ, как и в
     * публичном поиске каталога.
     */
    private static String toLikePattern(String search) {

        String normalized = search.trim().toLowerCase(Locale.ROOT);

        String escaped = normalized
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");

        return "%" + escaped + "%";
    }
}
