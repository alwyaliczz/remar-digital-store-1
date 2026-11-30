package com.digitalstore.service;

import com.digitalstore.dto.AdminReviewForm;
import com.digitalstore.dto.ReviewForm;
import com.digitalstore.dto.ReviewSummary;
import com.digitalstore.entity.Product;
import com.digitalstore.entity.ProductReview;
import com.digitalstore.entity.ProductVariant;
import com.digitalstore.enums.ReviewSource;
import com.digitalstore.repository.ProductRepository;
import com.digitalstore.repository.ProductReviewRepository;
import com.digitalstore.repository.ProductVariantRepository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.regex.Pattern;

@Service
@Transactional(readOnly = true)
public class ProductReviewService {

    // Ограничение длины текста отзыва
    public static final int MAX_TEXT_LENGTH = 300;

    // Сколько отзывов показывать на одной странице админки
    private static final int ADMIN_PAGE_SIZE = 40;

    private static final Pattern CONTROL_CHARACTERS =
            Pattern.compile("[\\p{Cntrl}&&[^\\n\\t]]");

    private static final Pattern REPEATED_SPACES =
            Pattern.compile("[ \\t]{2,}");

    private static final Pattern SPACES_AROUND_NEW_LINES =
            Pattern.compile("[ \\t]*\\n[ \\t]*");

    private static final Pattern REPEATED_NEW_LINES =
            Pattern.compile("\\n{3,}");

    private final ProductReviewRepository reviewRepository;
    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final ProductReviewGenerator reviewGenerator;

    public ProductReviewService(
            ProductReviewRepository reviewRepository,
            ProductRepository productRepository,
            ProductVariantRepository variantRepository,
            ProductReviewGenerator reviewGenerator
    ) {
        this.reviewRepository = reviewRepository;
        this.productRepository = productRepository;
        this.variantRepository = variantRepository;
        this.reviewGenerator = reviewGenerator;
    }

    // ==========================================
    // ОТЗЫВЫ ТОВАРА
    // ==========================================

    public List<ProductReview> getProductReviews(Long productId) {

        return reviewRepository
                .findByProductIdAndPublishedTrueOrderByCreatedAtDescIdDesc(
                        productId
                );
    }

    public ReviewSummary getSummary(Long productId) {

        return getSummaries(List.of(productId))
                .getOrDefault(productId, ReviewSummary.EMPTY);
    }

    /**
     * Сводка по нескольким товарам одним запросом.
     * В результат попадают все переданные товары, включая
     * те, у которых отзывов ещё нет.
     */
    public Map<Long, ReviewSummary> getSummaries(
            Collection<Long> productIds
    ) {

        Map<Long, ReviewSummary> summaries = new HashMap<>();

        if (productIds == null || productIds.isEmpty()) {
            return summaries;
        }

        for (Long productId : productIds) {
            summaries.put(productId, ReviewSummary.EMPTY);
        }

        for (ProductReviewRepository.ReviewSummaryRow row
                : reviewRepository.summarizeByProductIds(productIds)) {

            summaries.put(
                    row.getProductId(),
                    new ReviewSummary(
                            nullToZero(row.getReviewCount()),
                            nullToZero(row.getRatingSum())
                    )
            );
        }

        return summaries;
    }

    // ==========================================
    // ДОБАВЛЕНИЕ ОТЗЫВА С САЙТА
    // ==========================================

    /**
     * Сохраняет анонимный отзыв покупателя.
     *
     * <p>Название тарифа сохраняется снимком: если администратор
     * позже переименует тариф, история отзывов не изменится.</p>
     *
     * @throws IllegalArgumentException если оценка или тариф
     *         не проходят проверку
     */
    @Transactional
    public ProductReview addReview(
            Product product,
            ReviewForm form,
            List<ProductVariant> activeVariants
    ) {

        int rating = validateRating(form.getRating());

        ProductVariant variant = findVariant(
                form.getVariantId(),
                activeVariants
        );

        ProductReview review = new ProductReview();

        review.setProduct(product);
        review.setRating(rating);
        review.setText(normalizeText(form.getText()));
        review.setVariantName(variant.getName());
        review.setCreatedAt(LocalDateTime.now().withNano(0));
        review.setPublished(true);
        review.setSource(ReviewSource.CUSTOMER);

        return reviewRepository.save(review);
    }

    // ==========================================
    // ОТЗЫВЫ В АДМИНКЕ
    // ==========================================

    public Page<ProductReview> getAdminReviews(
            Long productId,
            Boolean published,
            int page
    ) {

        Pageable pageable = PageRequest.of(
                Math.max(page, 0),
                ADMIN_PAGE_SIZE
        );

        if (productId != null && published != null) {

            return reviewRepository
                    .findByProductIdAndPublishedOrderByCreatedAtDescIdDesc(
                            productId,
                            published,
                            pageable
                    );
        }

        if (productId != null) {

            return reviewRepository
                    .findByProductIdOrderByCreatedAtDescIdDesc(
                            productId,
                            pageable
                    );
        }

        if (published != null) {

            return reviewRepository
                    .findByPublishedOrderByCreatedAtDescIdDesc(
                            published,
                            pageable
                    );
        }

        return reviewRepository.findAllByOrderByCreatedAtDescIdDesc(
                pageable
        );
    }

    public long countPublished() {
        return reviewRepository.countByPublishedTrue();
    }

    public long countDrafts() {
        return reviewRepository.countByPublishedFalse();
    }

    public List<Product> getReviewProducts() {

        List<Product> products = new ArrayList<>(
                productRepository.findAllByOrderByIdDesc()
        );

        products.sort(Comparator.comparing(
                Product::getName,
                Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)
        ));

        return products;
    }

    public Product getProductForReview(Long productId) {

        if (productId == null) {
            throw new IllegalArgumentException("Выберите товар");
        }

        return productRepository.findById(productId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Товар не найден"
                ));
    }

    public ProductReview getAdminReview(Long reviewId) {

        return reviewRepository.findByIdWithProduct(reviewId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Отзыв не найден"
                ));
    }

    public List<String> getVariantNames(
            Long productId,
            String currentVariantName
    ) {

        List<String> names = new ArrayList<>();

        for (ProductVariant variant : variantRepository
                .findByProductIdOrderByIdAsc(productId)) {

            names.add(variant.getName());
        }

        // Старый тариф мог быть удалён, но отзыв всё равно
        // должен оставаться редактируемым.
        if (currentVariantName != null
                && !currentVariantName.isBlank()
                && !names.contains(currentVariantName)) {

            names.add(0, currentVariantName);
        }

        return names;
    }

    public AdminReviewForm newAdminReviewForm(Long productId) {

        AdminReviewForm form = new AdminReviewForm();

        form.setProductId(productId);
        form.setRating(5);
        form.setPublished(true);
        form.setCreatedAt(
                LocalDateTime.now().withSecond(0).withNano(0)
        );

        if (productId != null) {

            getProductForReview(productId);

            List<String> names = getVariantNames(productId, null);

            if (!names.isEmpty()) {
                form.setVariantName(names.get(0));
            }
        }

        return form;
    }

    public AdminReviewForm getAdminReviewForm(Long reviewId) {
        return getAdminReviewForm(getAdminReview(reviewId));
    }

    public AdminReviewForm getAdminReviewForm(ProductReview review) {

        AdminReviewForm form = new AdminReviewForm();

        form.setProductId(review.getProduct().getId());
        form.setRating(review.getRating());
        form.setVariantName(review.getVariantName());
        form.setText(review.getText());
        form.setCreatedAt(review.getCreatedAt());
        form.setPublished(Boolean.TRUE.equals(review.getPublished()));

        return form;
    }

    @Transactional
    public ProductReview createAdminReview(AdminReviewForm form) {

        Product product = getProductForReview(form.getProductId());

        ProductReview review = new ProductReview();

        review.setProduct(product);
        review.setSource(ReviewSource.ADMIN);

        applyAdminForm(review, form, product, null);

        markReviewsManaged(product);

        return reviewRepository.save(review);
    }

    @Transactional
    public ProductReview updateAdminReview(
            Long reviewId,
            AdminReviewForm form
    ) {

        ProductReview review = getAdminReview(reviewId);
        Product product = review.getProduct();

        applyAdminForm(
                review,
                form,
                product,
                review.getVariantName()
        );

        markReviewsManaged(product);

        return review;
    }

    @Transactional
    public void setPublished(Long reviewId, boolean published) {

        ProductReview review = getAdminReview(reviewId);

        review.setPublished(published);
        markReviewsManaged(review.getProduct());
    }

    /**
     * Создаёт черновики отзывов. Администратор может проверить
     * и отредактировать каждый из них перед публикацией.
     *
     * @return количество созданных черновиков
     */
    @Transactional
    public int generateDrafts(Long productId, int count) {

        Product product = getProductForReview(productId);

        List<ProductVariant> variants = variantRepository
                .findByProductIdAndActiveTrue(productId);

        if (variants.isEmpty()) {
            throw new IllegalArgumentException(
                    "У товара нет активных тарифов — сначала добавьте тариф"
            );
        }

        Set<String> existingTexts = new HashSet<>(
                reviewRepository.findTextsByProductId(productId)
        );

        Random random = new Random(
                System.nanoTime() ^ productId
        );

        List<ProductReviewGenerator.GeneratedReview> generated =
                reviewGenerator.generate(
                        product,
                        variants,
                        count,
                        existingTexts,
                        random
                );

        List<ProductReview> reviews = new ArrayList<>(
                generated.size()
        );

        for (ProductReviewGenerator.GeneratedReview item : generated) {

            ProductReview review = new ProductReview();

            review.setProduct(product);
            review.setRating(item.rating());
            review.setText(normalizeText(item.text()));
            review.setVariantName(item.variantName());
            review.setCreatedAt(item.createdAt());
            review.setPublished(false);
            review.setSource(ReviewSource.GENERATED);

            reviews.add(review);
        }

        reviewRepository.saveAll(reviews);

        markReviewsManaged(product);

        return reviews.size();
    }

    @Transactional
    public void deleteReview(Long reviewId) {

        ProductReview review = getAdminReview(reviewId);

        markReviewsManaged(review.getProduct());

        reviewRepository.delete(review);
    }

    // ==========================================
    // ПРОВЕРКИ И НОРМАЛИЗАЦИЯ
    // ==========================================

    private void applyAdminForm(
            ProductReview review,
            AdminReviewForm form,
            Product product,
            String existingVariantName
    ) {

        int rating = validateRating(form.getRating());
        String variantName = validateVariantName(
                product,
                form.getVariantName(),
                existingVariantName
        );

        if (form.getText() != null
                && form.getText().length() > MAX_TEXT_LENGTH) {

            throw new IllegalArgumentException(
                    "Текст отзыва не должен превышать "
                            + MAX_TEXT_LENGTH
                            + " символов"
            );
        }

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime createdAt = form.getCreatedAt() == null
                ? now
                : form.getCreatedAt();

        if (createdAt.isAfter(now.plusMinutes(1))) {
            throw new IllegalArgumentException(
                    "Дата публикации не может быть в будущем"
            );
        }

        if (product.getCreatedAt() != null
                && createdAt.isBefore(product.getCreatedAt())) {
            throw new IllegalArgumentException(
                    "Дата отзыва не может быть раньше создания карточки"
            );
        }

        review.setRating(rating);
        review.setText(normalizeText(form.getText()));
        review.setVariantName(variantName);
        review.setCreatedAt(createdAt.withNano(0));
        review.setPublished(
                form.getPublished() == null || form.getPublished()
        );
    }

    private String validateVariantName(
            Product product,
            String rawName,
            String existingVariantName
    ) {

        String name = rawName == null ? "" : rawName.trim();

        if (name.isEmpty()) {
            throw new IllegalArgumentException("Выберите тариф");
        }

        if (name.length() > 100) {
            throw new IllegalArgumentException(
                    "Название тарифа слишком длинное"
            );
        }

        List<ProductVariant> variants = variantRepository
                .findByProductIdOrderByIdAsc(product.getId());

        boolean known = variants.stream()
                .anyMatch(variant -> name.equals(variant.getName()));

        if (!known && !name.equals(existingVariantName)) {
            throw new IllegalArgumentException(
                    "Выберите тариф из списка"
            );
        }

        return name;
    }

    private int validateRating(Integer rating) {

        if (rating == null || rating < 1 || rating > 5) {
            throw new IllegalArgumentException(
                    "Поставьте оценку от 1 до 5"
            );
        }

        return rating;
    }

    private ProductVariant findVariant(
            Long variantId,
            List<ProductVariant> activeVariants
    ) {

        if (variantId == null) {
            throw new IllegalArgumentException("Выберите тариф");
        }

        if (activeVariants == null) {
            throw new IllegalArgumentException(
                    "Выбранный тариф недоступен"
            );
        }

        return activeVariants.stream()
                .filter(variant ->
                        variantId.equals(variant.getId())
                )
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "Выбранный тариф недоступен"
                ));
    }

    /**
     * Убирает лишние пробелы и управляющие символы.
     * Пустой текст превращается в null: отзыв будет только
     * со звёздами.
     */
    static String normalizeText(String text) {

        if (text == null) {
            return null;
        }

        String normalized = text.replace('\u00A0', ' ');

        normalized = CONTROL_CHARACTERS
                .matcher(normalized)
                .replaceAll("");

        normalized = REPEATED_SPACES
                .matcher(normalized)
                .replaceAll(" ");

        normalized = SPACES_AROUND_NEW_LINES
                .matcher(normalized)
                .replaceAll("\n");

        normalized = REPEATED_NEW_LINES
                .matcher(normalized)
                .replaceAll("\n\n");

        normalized = normalized.trim();

        if (normalized.isEmpty()) {
            return null;
        }

        if (normalized.length() > MAX_TEXT_LENGTH) {

            int end = MAX_TEXT_LENGTH;

            // Не разрываем суррогатную пару (эмодзи)
            if (Character.isHighSurrogate(
                    normalized.charAt(end - 1)
            )) {
                end--;
            }

            normalized = normalized.substring(0, end).trim();
        }

        return normalized;
    }

    private static void markReviewsManaged(Product product) {

        if (product != null && product.getReviewsSeededAt() == null) {
            product.setReviewsSeededAt(
                    LocalDateTime.now().withNano(0)
            );
        }
    }

    private static long nullToZero(Long value) {

        return value == null ? 0L : value;
    }
}
