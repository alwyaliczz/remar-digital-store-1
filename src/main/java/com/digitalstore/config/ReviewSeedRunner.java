package com.digitalstore.config;

import com.digitalstore.service.ProductReviewSeeder;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Запускает первичное заполнение отзывов после старта приложения.
 *
 * <p>Отключено в тестах через app.reviews.auto-seed=false.
 * Ошибка генерации не должна мешать запуску магазина.</p>
 */
@Component
@ConditionalOnProperty(
        prefix = "app.reviews",
        name = "auto-seed",
        havingValue = "true",
        matchIfMissing = true
)
public class ReviewSeedRunner implements ApplicationRunner {

    private static final Logger LOG =
            LoggerFactory.getLogger(ReviewSeedRunner.class);

    private final ProductReviewSeeder reviewSeeder;

    public ReviewSeedRunner(ProductReviewSeeder reviewSeeder) {
        this.reviewSeeder = reviewSeeder;
    }

    @Override
    public void run(ApplicationArguments args) {

        try {

            reviewSeeder.seedMissingReviews();

        } catch (Exception exception) {

            LOG.error(
                    "Не удалось выполнить первичное заполнение отзывов",
                    exception
            );
        }
    }
}
