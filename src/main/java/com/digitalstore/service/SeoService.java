
package com.digitalstore.service;

import com.digitalstore.dto.PageMeta;
import com.digitalstore.entity.Category;
import com.digitalstore.entity.InfoPage;
import com.digitalstore.entity.InfoPageSection;
import com.digitalstore.entity.Product;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Заголовки, описания и canonical для публичных страниц сайта.
 *
 * <p>Одна точка правды для SEO: главная, категории, карточка товара,
 * FAQ и страница «О магазине» получают готовый {@link PageMeta}.
 * Благодаря этому разметку можно покрыть unit-тестами, а шаблоны
 * остаются без логики формирования текста.</p>
 */
@Service
public class SeoService {

    public static final String SITE_NAME = "REMAR";

    // Длина описания, которую поисковые системы показывают
    // в сниппете без обрезки.
    private static final int MAX_DESCRIPTION_LENGTH = 200;

    private static final String DEFAULT_TITLE =
            "REMAR — подписки и цифровые сервисы с оплатой онлайн";

    private static final String DEFAULT_DESCRIPTION =
            "Подписки на нейросети, программы и приложения в одном каталоге. "
                    + "Цена и срок тарифа видны до оплаты, платёж проходит "
                    + "на защищённой странице PayAnyWay, статус заказа "
                    + "проверяется по номеру и email.";

    private final String baseUrl;

    public SeoService(
            @Value("${app.site.base-url}") String baseUrl
    ) {
        this.baseUrl = stripTrailingSlashes(baseUrl);
    }

    // ==========================================
    // ГЛАВНАЯ, КАТЕГОРИИ И ПОИСК
    // ==========================================

    public PageMeta home(Category category, String query) {

        String searchQuery = query == null ? "" : query.trim();

        // Страница результатов поиска не должна попадать
        // в индекс: она дублирует каталог и зависит от запроса.
        if (!searchQuery.isEmpty()) {

            return new PageMeta(
                    "Поиск: «" + searchQuery + "» — " + SITE_NAME,
                    fitDescription("Результаты поиска «" + searchQuery
                            + "» по каталогу REMAR: тарифы, цены и сроки "
                            + "цифровых подписок и сервисов."),
                    baseUrl + "/",
                    null,
                    "website",
                    PageMeta.NOINDEX_FOLLOW
            );
        }

        if (category != null) {

            return new PageMeta(
                    category.getName() + " — купить в " + SITE_NAME,
                    fitDescription(category.getName()
                            + ": тарифы и цены в каталоге REMAR. "
                            + "Стоимость и срок указаны до оплаты, "
                            + "платёж проходит через PayAnyWay, "
                            + "статус заказа проверяется по номеру и email."),
                    baseUrl + "/?category=" + encode(category.getSlug()),
                    null,
                    "website",
                    PageMeta.INDEX_FOLLOW
            );
        }

        return new PageMeta(
                DEFAULT_TITLE,
                DEFAULT_DESCRIPTION,
                baseUrl + "/",
                null,
                "website",
                PageMeta.INDEX_FOLLOW
        );
    }

    // ==========================================
    // КАРТОЧКА ТОВАРА
    // ==========================================

    /**
     * @param imageUrl  главное фото товара (относительный
     *                  или абсолютный адрес)
     * @param indexable {@code false} для административного
     *                  предпросмотра
     */
    public PageMeta product(
            Product product,
            String imageUrl,
            boolean indexable
    ) {

        return new PageMeta(
                productTitle(product),
                productDescription(product),
                absoluteUrl("/product/" + product.getSlug()),
                absoluteUrl(imageUrl),
                "product",
                indexable
                        ? PageMeta.INDEX_FOLLOW
                        : PageMeta.NOINDEX_NOFOLLOW
        );
    }

    // ==========================================
    // СТАТИЧЕСКИЕ СТРАНИЦЫ
    // ==========================================

    public PageMeta faq() {

        return new PageMeta(
                "Часто задаваемые вопросы о покупке и оплате — " + SITE_NAME,
                "Ответы на вопросы о покупке цифровых товаров в REMAR: "
                        + "как оформить заказ, как оплатить через PayAnyWay, "
                        + "как проверить статус оплаты и получить товар.",
                absoluteUrl("/faq"),
                null,
                "website",
                PageMeta.INDEX_FOLLOW
        );
    }

    public PageMeta about() {

        return new PageMeta(
                "О магазине " + SITE_NAME
                        + " — цифровые подписки и сервисы",
                "REMAR — магазин цифровых товаров: подписки на сервисы, "
                        + "ключи активации и пополнения. Как мы работаем, "
                        + "как проходит оплата и как получить заказ "
                        + "после оплаты.",
                absoluteUrl("/about"),
                null,
                "website",
                PageMeta.INDEX_FOLLOW
        );
    }

    // ==========================================
    // СПРАВКА И СТАТЬИ
    // ==========================================

    /**
     * Страница-список раздела: {@code /help} или {@code /articles}.
     */
    public PageMeta infoHub(InfoPageSection section) {

        if (section == InfoPageSection.ARTICLE) {

            return new PageMeta(
                    "Статьи о цифровых подписках — " + SITE_NAME,
                    "Разборы и инструкции REMAR: как выбрать тариф, "
                            + "проверить оплату и получить доступ "
                            + "к подписке после покупки.",
                    absoluteUrl(section.getPathPrefix()),
                    null,
                    "website",
                    PageMeta.INDEX_FOLLOW
            );
        }

        return new PageMeta(
                "Помощь: покупка и оплата цифровых товаров — "
                        + SITE_NAME,
                "Как купить подписку в REMAR, оплатить заказ, "
                        + "проверить платёж и получить доступ. "
                        + "Пошаговые инструкции и ответы на частые вопросы.",
                absoluteUrl(section.getPathPrefix()),
                null,
                "website",
                PageMeta.INDEX_FOLLOW
        );
    }

    /**
     * Информационная страница: справка или статья.
     *
     * <p>Заголовок и описание берутся из базы. Если описание
     * не заполнено, подставляется нейтральный текст, чтобы
     * страница не отдавала пустой {@code description}.</p>
     */
    public PageMeta infoPage(InfoPage page) {

        String description = page.getMetaDescription();

        if (description.isBlank()) {

            description = "Материал REMAR: " + page.getTitle();
        }

        return new PageMeta(
                withSiteName(page.getMetaTitle()),
                fitDescription(description),
                absoluteUrl(page.getPublicPath()),
                null,
                "article",
                PageMeta.INDEX_FOLLOW
        );
    }

    // ==========================================
    // АДРЕСА
    // ==========================================

    /**
     * Приводит путь к абсолютному адресу: Open Graph и JSON-LD
     * требуют полных URL.
     */
    public String absoluteUrl(String path) {

        if (path == null || path.isBlank()) {
            return null;
        }

        String value = path.trim();

        if (value.startsWith("http://") || value.startsWith("https://")) {
            return value;
        }

        if (!value.startsWith("/")) {
            value = "/" + value;
        }

        return baseUrl + value;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    // ==========================================
    // ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ
    // ==========================================

    /**
     * Добавляет название магазина, если его ещё нет в заголовке.
     */
    private static String withSiteName(String title) {

        String value = title == null ? "" : title.trim();

        if (value.isEmpty()) {
            return SITE_NAME;
        }

        if (value.toLowerCase(Locale.ROOT)
                .contains(SITE_NAME.toLowerCase(Locale.ROOT))) {

            return value;
        }

        return value + " — " + SITE_NAME;
    }

    private static String productTitle(Product product) {

        String seoTitle = trimToNull(product.getSeoTitle());

        if (seoTitle != null) {
            return seoTitle;
        }

        return product.getName() + " — купить в " + SITE_NAME;
    }

    private static String productDescription(Product product) {

        String seoDescription = trimToNull(product.getSeoDescription());

        if (seoDescription != null) {
            return fitDescription(seoDescription);
        }

        String description = trimToNull(product.getDescription());

        if (description != null) {
            return fitDescription(description);
        }

        return fitDescription("Купить " + product.getName() + " в REMAR: "
                + "тарифы, цены и сроки указаны до оплаты, "
                + "оплата проходит через PayAnyWay, "
                + "доступ передаётся менеджером "
                + "после подтверждения платежа.");
    }

    /**
     * Схлопывает пробелы и обрезает описание по границе слова.
     */
    static String fitDescription(String value) {

        if (value == null) {
            return "";
        }

        String normalized = value
                .replaceAll("\\s+", " ")
                .trim();

        if (normalized.length() <= MAX_DESCRIPTION_LENGTH) {
            return normalized;
        }

        int end = normalized.lastIndexOf(
                ' ',
                MAX_DESCRIPTION_LENGTH - 1
        );

        if (end <= 0) {
            end = MAX_DESCRIPTION_LENGTH - 1;
        }

        return normalized.substring(0, end).trim() + "…";
    }

    private static String stripTrailingSlashes(String value) {

        if (value == null || value.isBlank()) {
            return "";
        }

        return value.trim().replaceAll("/+$", "");
    }

    private static String encode(String value) {

        if (value == null) {
            return "";
        }

        return URLEncoder
                .encode(value, StandardCharsets.UTF_8)
                .replace("+", "%20");
    }

    private static String trimToNull(String value) {

        if (value == null) {
            return null;
        }

        String trimmed = value.trim();

        return trimmed.isEmpty() ? null : trimmed;
    }
}
