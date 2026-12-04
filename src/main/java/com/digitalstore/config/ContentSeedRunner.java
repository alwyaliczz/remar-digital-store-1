package com.digitalstore.config;

import com.digitalstore.service.ContentSeeder;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Запускает первичное наполнение справки, статей и FAQ.
 *
 * <p>Отключено в тестах через app.content.auto-seed=false.
 * Ошибка наполнения не должна мешать запуску магазина:
 * витрина работает и без информационных страниц.</p>
 */
@Component
@ConditionalOnProperty(
        prefix = "app.content",
        name = "auto-seed",
        havingValue = "true",
        matchIfMissing = true
)
public class ContentSeedRunner implements ApplicationRunner {

    private static final Logger LOG =
            LoggerFactory.getLogger(ContentSeedRunner.class);

    private final ContentSeeder contentSeeder;

    public ContentSeedRunner(ContentSeeder contentSeeder) {
        this.contentSeeder = contentSeeder;
    }

    @Override
    public void run(ApplicationArguments args) {

        try {

            ContentSeeder.SeedReport report =
                    contentSeeder.seedMissingContent();

            if (!report.isEmpty()) {

                LOG.info(
                        "Начальное наполнение: страниц {}, вопросов {}",
                        report.pages(),
                        report.faqItems()
                );
            }

        } catch (Exception exception) {

            LOG.error(
                    "Не удалось выполнить начальное наполнение контента",
                    exception
            );
        }
    }
}
