package com.digitalstore.service;

import com.digitalstore.entity.Product;
import com.digitalstore.entity.ProductVariant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Генератор отзывов для первичного заполнения и админки.
 *
 * <p>Даты всегда позже создания карточки и не уходят глубже
 * последних 120 дней. Внутри одного товара тексты не повторяются.</p>
 */
@Component
public class ProductReviewGenerator {

    static final int MAX_REVIEWS = 50;
    static final int MAX_HISTORY_DAYS = 120;

    private static final double NO_TEXT_CHANCE = 0.18;
    private static final Pattern SPACES = Pattern.compile("\\s+");

    private final List<String> excludedSeedProducts;

    public ProductReviewGenerator(
            @Value("${app.reviews.seed-excluded-products:albion,альбион}")
            String excludedProducts
    ) {
        this.excludedSeedProducts = parseTokens(excludedProducts);
    }

    /**
     * Товары, для которых первичная генерация не создаёт отзывы.
     */
    public boolean isSeedExcluded(Product product) {

        String haystack = (product.getName() == null
                ? ""
                : product.getName())
                + " "
                + (product.getSlug() == null
                ? ""
                : product.getSlug());

        haystack = haystack.toLowerCase(Locale.ROOT);

        for (String token : excludedSeedProducts) {
            if (haystack.contains(token)) {
                return true;
            }
        }

        return false;
    }

    /**
     * Сколько отзывов создать при первичном заполнении.
     *
     * <p>Часть товаров намеренно остаётся без отзывов. Совсем
     * новые карточки тоже не получают отзывов: за несколько часов
     * их просто не успели бы оставить.</p>
     */
    public int autoSeedCount(
            Product product,
            int activeVariantCount,
            LocalDateTime now
    ) {

        if (activeVariantCount <= 0 || isSeedExcluded(product)) {
            return 0;
        }

        long productId = product.getId() == null
                ? 0L
                : product.getId();

        Random random = new Random(31L * productId + 11L);

        // Примерно каждый девятый товар остаётся без отзывов
        if (random.nextInt(9) == 0) {
            return 0;
        }

        LocalDateTime createdAt = product.getCreatedAt();

        if (createdAt == null) {
            return 4 + random.nextInt(5);
        }

        long ageHours = Duration.between(createdAt, now).toHours();

        if (ageHours < 24) {
            return 0;
        }

        if (ageHours < 72) {
            return 1 + random.nextInt(3);
        }

        if (ageHours < 24 * 14) {
            return 2 + random.nextInt(4);
        }

        if (ageHours < 24 * 60) {
            return 3 + random.nextInt(6);
        }

        return 3 + random.nextInt(13);
    }

    public List<GeneratedReview> generate(
            Product product,
            List<ProductVariant> variants,
            int count,
            Set<String> existingTexts,
            Random random
    ) {
        return generate(
                product,
                variants,
                count,
                existingTexts,
                random,
                LocalDateTime.now()
        );
    }

    /**
     * Перегрузка с явным «сейчас» — для стабильных тестов.
     */
    List<GeneratedReview> generate(
            Product product,
            List<ProductVariant> variants,
            int count,
            Set<String> existingTexts,
            Random random,
            LocalDateTime now
    ) {

        if (count < 1 || count > MAX_REVIEWS) {
            throw new IllegalArgumentException(
                    "Количество отзывов должно быть от 1 до "
                            + MAX_REVIEWS
            );
        }

        if (variants == null || variants.isEmpty()) {
            throw new IllegalArgumentException(
                    "У товара нет тарифов — сначала добавьте хотя бы один"
            );
        }

        Set<String> used = new HashSet<>();

        if (existingTexts != null) {
            for (String text : existingTexts) {
                used.add(textKey(text));
            }
        }

        List<String> five = available(
                ReviewTextCatalog.FIVE_STAR,
                used
        );
        List<String> four = available(
                ReviewTextCatalog.FOUR_STAR,
                used
        );
        List<String> three = available(
                ReviewTextCatalog.THREE_STAR,
                used
        );

        Collections.shuffle(five, random);
        Collections.shuffle(four, random);
        Collections.shuffle(three, random);

        List<GeneratedReview> reviews = new ArrayList<>(count);

        for (int index = 0; index < count; index++) {

            // Первый отзыв всегда с текстом: набор только
            // из звёзд выглядит подозрительно.
            int rating = index == 0
                    ? 5
                    : pickRating(random);

            boolean withText = index == 0
                    || random.nextDouble() >= NO_TEXT_CHANCE;

            String text = null;

            if (withText) {
                text = takeText(rating, five, four, three);
            }

            reviews.add(new GeneratedReview(
                    rating,
                    text,
                    chooseVariant(variants, random),
                    null
            ));
        }

        List<LocalDateTime> dates = buildDates(
                product,
                count,
                now.withNano(0),
                random
        );

        List<GeneratedReview> withDates = new ArrayList<>(count);

        for (int index = 0; index < reviews.size(); index++) {

            GeneratedReview review = reviews.get(index);

            withDates.add(new GeneratedReview(
                    review.rating(),
                    review.text(),
                    review.variantName(),
                    dates.get(index)
            ));
        }

        return withDates;
    }

    private static String takeText(
            int rating,
            List<String> five,
            List<String> four,
            List<String> three
    ) {

        List<String> pool = switch (rating) {
            case 3 -> three;
            case 4 -> four;
            default -> five;
        };

        if (!pool.isEmpty()) {
            return pool.remove(0);
        }

        // Если для оценки тексты закончились, лучше оставить
        // только звёзды, чем повторять чужую формулировку.
        return null;
    }

    private static int pickRating(Random random) {

        double roll = random.nextDouble();

        if (roll < 0.01) {
            return 3;
        }

        if (roll < 0.09) {
            return 4;
        }

        return 5;
    }

    private static List<String> available(
            String[] source,
            Set<String> used
    ) {

        Set<String> unique = new LinkedHashSet<>();

        for (String text : source) {

            String key = textKey(text);

            if (!used.contains(key)) {
                unique.add(text);
            }
        }

        return new ArrayList<>(unique);
    }

    private static String chooseVariant(
            List<ProductVariant> variants,
            Random random
    ) {

        List<ProductVariant> sorted = variants.stream()
                .sorted((first, second) -> price(first)
                        .compareTo(price(second)))
                .toList();

        double[] weights = new double[sorted.size()];
        double total = 0;

        for (int index = 0; index < sorted.size(); index++) {

            weights[index] = Math.pow(0.45, index);
            total += weights[index];
        }

        double target = random.nextDouble() * total;
        int selected = 0;

        while (selected < weights.length - 1
                && target > weights[selected]) {

            target -= weights[selected];
            selected++;
        }

        return sorted.get(selected).getName();
    }

    private static BigDecimal price(ProductVariant variant) {

        return variant.getPrice() == null
                ? BigDecimal.ZERO
                : variant.getPrice();
    }

    /**
     * Равномерно распределяет даты по доступному периоду и
     * перемешивает их, чтобы порядок текстов не был привязан
     * к возрасту отзыва.
     */
    private static List<LocalDateTime> buildDates(
            Product product,
            int count,
            LocalDateTime now,
            Random random
    ) {

        LocalDateTime createdAt = product.getCreatedAt();
        LocalDateTime earliest = createdAt == null
                ? now.minusDays(90)
                : createdAt;

        if (earliest.isAfter(now)) {
            earliest = now.minusMinutes(1);
        }

        LocalDateTime recentLimit = now.minusDays(MAX_HISTORY_DAYS);
        LocalDateTime start = earliest.isAfter(recentLimit)
                ? earliest
                : recentLimit;

        if (start.isAfter(now)) {
            start = now.minusMinutes(1);
        }

        long window = Math.max(
                0,
                Duration.between(start, now).toMillis()
        );

        // Для только что созданной карточки оставляем небольшой
        // запас, но не уходим далеко раньше её создания.
        long minimumWindow = Math.max(1_000L, count * 1_000L);

        if (window < minimumWindow) {

            LocalDateTime adjusted = now.minusSeconds(count + 1L);

            if (createdAt != null
                    && adjusted.isBefore(createdAt.minusHours(1))) {
                adjusted = createdAt.minusHours(1);
            }

            start = adjusted;
            window = Math.max(
                    1_000L,
                    Duration.between(start, now).toMillis()
            );
        }

        List<LocalDateTime> dates = new ArrayList<>(count);
        Set<Long> usedOffsets = new HashSet<>();

        for (int index = 0; index < count; index++) {

            long offset = (long) (
                    (index + random.nextDouble()) * window / count
            );

            offset = Math.max(0, Math.min(window, offset));

            while (!usedOffsets.add(offset)) {
                offset = offset + 1 > window
                        ? 0
                        : offset + 1;
            }

            dates.add(start.plusNanos(offset * 1_000_000L));
        }

        Collections.shuffle(dates, random);

        return dates;
    }

    private static List<String> parseTokens(String value) {

        List<String> tokens = new ArrayList<>();

        if (value == null) {
            return tokens;
        }

        for (String part : value.split(",")) {

            String token = part.trim().toLowerCase(Locale.ROOT);

            if (!token.isBlank()) {
                tokens.add(token);
            }
        }

        return tokens;
    }

    private static String textKey(String text) {

        if (text == null) {
            return "";
        }

        return SPACES.matcher(
                text.toLowerCase(Locale.ROOT)
        ).replaceAll(" ").trim();
    }

    public record GeneratedReview(
            int rating,
            String text,
            String variantName,
            LocalDateTime createdAt
    ) {
    }
}
