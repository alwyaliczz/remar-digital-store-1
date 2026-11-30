
package com.digitalstore.service;

import com.digitalstore.entity.Category;
import com.digitalstore.repository.CategoryRepository;
import com.digitalstore.service.YandexXlsxParser.YandexProduct;

import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Распределение импортированных карточек по категориям каталога.
 *
 * <p>В выгрузке Маркета карточки уже разложены по своим
 * категориям («Категория на Маркете»), но названия этих
 * категорий не совпадают с категориями магазина. Резолвер
 * ищет ключевые слова пути Маркета, названия и бренда
 * и выбирает категорию магазина по первому подходящему
 * правилу.</p>
 *
 * <p>Порядок правил важен: сначала узкие типы товаров
 * (нейросети, ключи, программы), затем игры и подписки.
 * Если ни одно правило не сработало или категории
 * с нужным slug нет в каталоге, используется категория,
 * выбранная в форме импорта.</p>
 */
@Service
public class ImportCategoryResolver {

    private record Rule(String categorySlug, List<String> keywords) {
    }

    private static final List<Rule> RULES = List.of(
            new Rule("ai", List.of(
                    "нейросет", "нейрон", "искусственн",
                    "gpt", "chatgpt", "midjourney", "claude", "gemini",
                    "copilot", "deepseek", "suno", "runway",
                    "seedance", "kling", "sora", "perplexity",
                    "grok", "llama", "ai"
            )),
            new Rule("keys", List.of(
                    "ключ", "key", "лицензи", "licen",
                    "активац", "аккаунт", "account"
            )),
            new Rule("software", List.of(
                    "программ", "software", "софт",
                    "windows", "office", "adobe", "photoshop",
                    "антивирус", "утилит"
            )),
            new Rule("games", List.of(
                    "игров", "игра", "game", "гейм",
                    "валют", "currency", "steam", "xbox",
                    "playstation", "nintendo", "battle.net", "донат"
            )),
            new Rule("other-apps", List.of(
                    "подписк", "subscription", "сервис"
            ))
    );

    private final CategoryRepository categoryRepository;

    public ImportCategoryResolver(CategoryRepository categoryRepository) {
        this.categoryRepository = categoryRepository;
    }

    /**
     * Категория магазина для строки выгрузки.
     *
     * @param row      товар из файла Маркета
     * @param fallback категория, выбранная в форме импорта
     */
    public Category resolve(YandexProduct row, Category fallback) {

        String text = (
                nullToEmpty(row.marketCategory()) + " "
                        + nullToEmpty(row.name()) + " "
                        + nullToEmpty(row.brand())
        ).toLowerCase(Locale.ROOT);

        for (Rule rule : RULES) {

            if (!matches(text, rule.keywords())) {
                continue;
            }

            Category category = categoryRepository
                    .findBySlug(rule.categorySlug())
                    .orElse(null);

            if (category != null) {
                return category;
            }
        }

        return fallback;
    }

    private static boolean matches(
            String text,
            List<String> keywords
    ) {

        for (String keyword : keywords) {

            if (isLatin(keyword)) {

                Pattern pattern = Pattern.compile(
                        "(?<![a-z0-9])"
                                + Pattern.quote(keyword)
                                + "(?![a-z0-9])"
                );

                if (pattern.matcher(text).find()) {
                    return true;
                }

            } else if (text.contains(keyword)) {
                return true;
            }
        }

        return false;
    }

    private static boolean isLatin(String value) {

        for (char symbol : value.toCharArray()) {

            if (symbol > 127) {
                return false;
            }
        }

        return true;
    }

    private static String nullToEmpty(String value) {

        return value == null ? "" : value;
    }
}
