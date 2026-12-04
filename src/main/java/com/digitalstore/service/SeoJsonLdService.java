
package com.digitalstore.service;

import com.digitalstore.dto.Breadcrumb;
import com.digitalstore.dto.ReviewSummary;
import com.digitalstore.entity.FaqItem;
import com.digitalstore.entity.InfoPage;
import com.digitalstore.entity.Product;
import com.digitalstore.entity.ProductImage;
import com.digitalstore.entity.ProductVariant;
import com.digitalstore.entity.SiteSettings;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Структурированные данные schema.org (JSON-LD).
 *
 * <p>Разметка нужна двум каналам: классическому поиску
 * (расширенные сниппеты, хлебные крошки, цены и рейтинги)
 * и ответным системам на базе ИИ, которые разбирают страницу
 * на факты. Поэтому в разметку попадают только те данные,
 * что видит и покупатель: название, описание, цена, валюта,
 * наличие и рейтинг.</p>
 *
 * <p>Строки собирает Jackson, чтобы не экранировать кавычки
 * вручную. После сериализации символ {@code <} заменяется
 * на {@code \u003C}: иначе содержимое описания могло бы
 * закрыть тег {@code script}.</p>
 */
@Service
public class SeoJsonLdService {

    private static final String SCHEMA = "https://schema.org";

    private static final String IN_STOCK =
            SCHEMA + "/InStock";

    private static final String OUT_OF_STOCK =
            SCHEMA + "/OutOfStock";

    // Сколько фото товара отдавать в разметку
    private static final int MAX_IMAGES = 6;

    private final ObjectMapper objectMapper;
    private final SiteSettingsService siteSettingsService;
    private final MarketplaceService marketplaceService;
    private final String baseUrl;

    public SeoJsonLdService(
            ObjectMapper objectMapper,
            SiteSettingsService siteSettingsService,
            MarketplaceService marketplaceService,
            @Value("${app.site.base-url}") String baseUrl
    ) {
        this.objectMapper = objectMapper;
        this.siteSettingsService = siteSettingsService;
        this.marketplaceService = marketplaceService;
        this.baseUrl = stripTrailingSlashes(baseUrl);
    }

    // ==========================================
    // ОРГАНИЗАЦИЯ И САЙТ
    // ==========================================

    public String organizationId() {
        return baseUrl + "/#organization";
    }

    public String websiteId() {
        return baseUrl + "/#website";
    }

    /**
     * Магазин как организация: что продаёт, в какой валюте,
     * чем принимает оплату и где отвечает покупателям.
     */
    public String organization() {

        ObjectNode node = objectMapper.createObjectNode();

        node.put("@context", SCHEMA);
        node.put("@type", "OnlineStore");
        node.put("@id", organizationId());
        node.put("name", SeoService.SITE_NAME);
        node.put("url", baseUrl + "/");
        node.put("description", "REMAR — интернет-магазин цифровых "
                + "товаров: подписки на нейросети и сервисы, ключи "
                + "активации и пополнения. Оплата проходит на стороне "
                + "PayAnyWay, доступ передаётся после подтверждения "
                + "платежа.");
        node.put("currenciesAccepted", "RUB");
        node.put("paymentAccepted", "Банковская карта, PayAnyWay");

        SiteSettings settings = readSettings();

        // Год основания — только подтверждённый факт из настроек.
        if (settings.getSinceYear() != null) {
            node.put(
                    "foundingDate",
                    String.valueOf(settings.getSinceYear())
            );
        }

        ArrayNode languages = objectMapper.createArrayNode();
        languages.add("ru");
        node.set("availableLanguage", languages);

        ArrayNode sameAs = objectMapper.createArrayNode();

        // Мессенджеры — не только ссылки для sameAs, но и каналы
        // поддержки: из них собирается contactPoint.
        ArrayNode supportUrls = objectMapper.createArrayNode();

        if (hasText(settings.getTelegramUrl())) {
            sameAs.add(settings.getTelegramUrl().trim());
            supportUrls.add(settings.getTelegramUrl().trim());
        }

        if (hasText(settings.getMaxUrl())) {
            sameAs.add(settings.getMaxUrl().trim());
            supportUrls.add(settings.getMaxUrl().trim());
        }

        // Аккаунты продавца на маркетплейсах: подтверждают,
        // что это тот же магазин, а не сторонний перекупщик.
        if (marketplaceService != null) {

            for (String marketplaceUrl : marketplaceService.getSameAsUrls()) {

                if (hasText(marketplaceUrl)) {
                    sameAs.add(marketplaceUrl.trim());
                }
            }
        }

        if (!sameAs.isEmpty()) {

            node.set("sameAs", sameAs);

            ArrayNode points = objectMapper.createArrayNode();

            for (int index = 0; index < supportUrls.size(); index++) {

                ObjectNode point = objectMapper.createObjectNode();

                point.put("@type", "ContactPoint");
                point.put("contactType", "customer support");
                point.put("url", supportUrls.get(index).asText());

                ArrayNode pointLanguages = objectMapper.createArrayNode();

                pointLanguages.add("ru");

                point.set("availableLanguage", pointLanguages);

                points.add(point);
            }

            node.set("contactPoint", points);
        }

        return toJson(node);
    }

    /**
     * Сайт с поиском по каталогу: поисковики используют его
     * для формы быстрого перехода, ИИ-сервисы — для навигации.
     */
    public String website() {

        ObjectNode node = objectMapper.createObjectNode();

        node.put("@context", SCHEMA);
        node.put("@type", "WebSite");
        node.put("@id", websiteId());
        node.put("name", SeoService.SITE_NAME);
        node.put("url", baseUrl + "/");
        node.put("inLanguage", "ru");

        ObjectNode publisher = objectMapper.createObjectNode();

        publisher.put("@id", organizationId());

        node.set("publisher", publisher);

        ObjectNode action = objectMapper.createObjectNode();

        action.put("@type", "SearchAction");

        ObjectNode target = objectMapper.createObjectNode();

        target.put("@type", "EntryPoint");
        target.put("urlTemplate", baseUrl + "/?q={search_term_string}");

        action.set("target", target);
        action.put("query-input", "required name=search_term_string");

        node.set("potentialAction", action);

        return toJson(node);
    }

    // ==========================================
    // КАТАЛОГ
    // ==========================================

    /**
     * Список товаров на главной: помогает поиску понять,
     * что каталог — это набор карточек, а не набор текста.
     *
     * @param minimumPrices минимальная цена товара
     *                      (может быть {@code null})
     */
    public String itemList(
            List<Product> products,
            Map<Long, BigDecimal> minimumPrices
    ) {

        ObjectNode node = objectMapper.createObjectNode();

        node.put("@context", SCHEMA);
        node.put("@type", "ItemList");
        node.put("name", "Каталог цифровых товаров REMAR");
        node.put("numberOfItems", products.size());

        ArrayNode elements = objectMapper.createArrayNode();

        int position = 0;

        for (Product product : products) {

            if (product == null || !hasText(product.getSlug())) {
                continue;
            }

            position++;

            ObjectNode item = objectMapper.createObjectNode();

            item.put("@type", "ListItem");
            item.put("position", position);
            item.put("name", product.getName());
            item.put(
                    "url",
                    baseUrl + "/product/" + product.getSlug()
            );

            BigDecimal price = minimumPrices == null
                    ? null
                    : minimumPrices.get(product.getId());

            if (price != null) {
                item.put("description", "от " + money(price) + " ₽");
            }

            elements.add(item);
        }

        node.set("itemListElement", elements);

        return toJson(node);
    }

    // ==========================================
    // КАРТОЧКА ТОВАРА
    // ==========================================

    /**
     * Карточка товара с агрегированной ценой, наличием
     * и рейтингом отзывов.
     */
    public String product(
            Product product,
            Collection<ProductVariant> variants,
            Collection<ProductImage> images,
            ReviewSummary summary,
            String url
    ) {

        ObjectNode node = objectMapper.createObjectNode();

        node.put("@context", SCHEMA);
        node.put("@type", "Product");
        node.put("name", product.getName());
        node.put("url", url);
        node.put("sku", product.getSlug());

        String description = plainText(
                hasText(product.getSeoDescription())
                        ? product.getSeoDescription()
                        : product.getDescription()
        );

        if (!description.isEmpty()) {
            node.put("description", description);
        }

        if (product.getCategory() != null) {
            node.put("category", product.getCategory().getName());
        }

        ObjectNode brand = objectMapper.createObjectNode();

        brand.put("@type", "Brand");
        brand.put("name", SeoService.SITE_NAME);

        node.set("brand", brand);

        ArrayNode imageList = imageUrls(product, images);

        if (!imageList.isEmpty()) {
            node.set("image", imageList);
        }

        ObjectNode offers = aggregateOffer(product, variants, url);

        if (offers != null) {
            node.set("offers", offers);
        }

        if (summary != null && summary.getCount() > 0) {

            ObjectNode rating = objectMapper.createObjectNode();

            rating.put("@type", "AggregateRating");
            rating.put(
                    "ratingValue",
                    String.format(
                            Locale.US,
                            "%.1f",
                            summary.getAverage()
                    )
            );
            rating.put(
                    "reviewCount",
                    summary.getCount()
            );

            node.set("aggregateRating", rating);
        }

        // Цифровой товар не требует физической доставки.
        node.put("isFamilyFriendly", true);

        return toJson(node);
    }

    /**
     * Хлебные крошки: главная → категория → товар.
     */
    public String breadcrumbs(
            Product product,
            String productUrl
    ) {

        ObjectNode node = objectMapper.createObjectNode();

        node.put("@context", SCHEMA);
        node.put("@type", "BreadcrumbList");

        ArrayNode items = objectMapper.createArrayNode();

        items.add(breadcrumb(
                1,
                "Главная",
                baseUrl + "/"
        ));

        int position = 1;

        if (product.getCategory() != null
                && hasText(product.getCategory().getName())) {

            position++;

            String categoryUrl = hasText(product.getCategory().getSlug())
                    ? baseUrl + "/?category="
                    + product.getCategory().getSlug()
                    : baseUrl + "/";

            items.add(breadcrumb(
                    position,
                    product.getCategory().getName(),
                    categoryUrl
            ));
        }

        position++;

        items.add(breadcrumb(
                position,
                product.getName(),
                productUrl
        ));

        node.set("itemListElement", items);

        return toJson(node);
    }

    // ==========================================
    // FAQ И СТРАНИЦА «О МАГАЗИНЕ»
    // ==========================================

    /**
     * Разметка FAQ. Тексты берутся из тех же записей, что
     * выводятся на странице, поэтому разметка совпадает
     * с видимым содержимым.
     */
    public String faq(List<FaqItem> items) {

        ObjectNode node = objectMapper.createObjectNode();

        node.put("@context", SCHEMA);
        node.put("@type", "FAQPage");
        node.put("url", baseUrl + "/faq");

        ArrayNode questions = objectMapper.createArrayNode();

        if (items != null) {

            for (FaqItem item : items) {

                if (item == null
                        || !hasText(item.getQuestion())
                        || !hasText(item.getAnswerText())) {
                    continue;
                }

                ObjectNode question = objectMapper.createObjectNode();

                question.put("@type", "Question");
                question.put("name", item.getQuestion().trim());

                ObjectNode accepted = objectMapper.createObjectNode();

                accepted.put("@type", "Answer");
                accepted.put("text", item.getAnswerText());

                question.set("acceptedAnswer", accepted);

                questions.add(question);
            }
        }

        node.set("mainEntity", questions);

        return toJson(node);
    }

    /**
     * Статья или справка: заголовок, описание, даты и автор.
     *
     * <p>Дата публикации берётся из момента первой публикации,
     * дата изменения — из последнего сохранения: поисковые
     * системы показывают её в сниппете.</p>
     */
    public String article(InfoPage page, String url) {

        ObjectNode node = objectMapper.createObjectNode();

        node.put("@context", SCHEMA);
        node.put("@type", "Article");
        node.put("headline", page.getMetaTitle());
        node.put("url", url);
        node.put("inLanguage", "ru");

        String description = page.getMetaDescription();

        if (hasText(description)) {
            node.put("description", description);
        }

        if (page.getPublishedAt() != null) {
            node.put("datePublished", page.getPublishedAt().toString());
        }

        if (page.getUpdatedAt() != null) {
            node.put("dateModified", page.getUpdatedAt().toString());
        }

        ObjectNode mainEntity = objectMapper.createObjectNode();

        mainEntity.put("@id", url);

        node.set("mainEntityOfPage", mainEntity);

        ObjectNode author = objectMapper.createObjectNode();

        author.put("@id", organizationId());

        node.set("author", author);
        node.set("publisher", author);

        return toJson(node);
    }

    /**
     * Произвольная цепочка хлебных крошек.
     */
    public String breadcrumbs(List<Breadcrumb> levels) {

        ObjectNode node = objectMapper.createObjectNode();

        node.put("@context", SCHEMA);
        node.put("@type", "BreadcrumbList");

        ArrayNode items = objectMapper.createArrayNode();

        int position = 0;

        if (levels != null) {

            for (Breadcrumb level : levels) {

                if (level == null || !hasText(level.name())) {
                    continue;
                }

                position++;

                items.add(breadcrumb(
                        position,
                        level.name(),
                        level.url()
                ));
            }
        }

        node.set("itemListElement", items);

        return toJson(node);
    }

    /**
     * Страница «О магазине»: кто мы, чем торгуем и как проходит
     * заказ. ИИ-сервисы используют такие страницы как источник
     * сведений о продавце.
     */
    public String aboutPage() {

        ObjectNode node = objectMapper.createObjectNode();

        node.put("@context", SCHEMA);
        node.put("@type", "AboutPage");
        node.put("url", baseUrl + "/about");
        node.put("name", "О магазине " + SeoService.SITE_NAME);
        node.put("inLanguage", "ru");
        node.put("description", "REMAR — магазин цифровых товаров: "
                + "подписки на сервисы, ключи активации и пополнения. "
                + "Оплата проходит через PayAnyWay, заказ передаётся "
                + "в Telegram или MAX после подтверждения платежа.");

        ObjectNode about = objectMapper.createObjectNode();

        about.put("@type", "OnlineStore");
        about.put("@id", organizationId());
        about.put("name", SeoService.SITE_NAME);
        about.put("url", baseUrl + "/");

        node.set("about", about);

        ObjectNode isPartOf = objectMapper.createObjectNode();

        isPartOf.put("@id", websiteId());

        node.set("isPartOf", isPartOf);

        return toJson(node);
    }

    // ==========================================
    // ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ
    // ==========================================

    /**
     * Агрегированное предложение по активным тарифам.
     * Наличие зависит от того, есть ли что купить.
     */
    private ObjectNode aggregateOffer(
            Product product,
            Collection<ProductVariant> variants,
            String url
    ) {

        BigDecimal lowPrice = null;
        BigDecimal highPrice = null;
        int offerCount = 0;

        boolean purchasable = Boolean.TRUE.equals(product.getActive());

        if (variants != null && purchasable) {

            for (ProductVariant variant : variants) {

                if (variant == null
                        || variant.getPrice() == null
                        || !Boolean.TRUE.equals(variant.getActive())) {
                    continue;
                }

                BigDecimal price = variant.getPrice();

                lowPrice = lowPrice == null
                        || price.compareTo(lowPrice) < 0
                        ? price
                        : lowPrice;

                highPrice = highPrice == null
                        || price.compareTo(highPrice) > 0
                        ? price
                        : highPrice;

                offerCount++;
            }
        }

        ObjectNode offer = objectMapper.createObjectNode();

        offer.put("@type", "AggregateOffer");
        offer.put("priceCurrency", "RUB");
        offer.put(
                "availability",
                offerCount > 0 ? IN_STOCK : OUT_OF_STOCK
        );
        offer.put("offerCount", offerCount);

        if (offerCount > 0) {
            offer.put("lowPrice", money(lowPrice));
            offer.put("highPrice", money(highPrice));
        }

        offer.put("url", url);

        ObjectNode seller = objectMapper.createObjectNode();

        seller.put("@id", organizationId());

        offer.set("seller", seller);

        return offer;
    }

    private ObjectNode breadcrumb(
            int position,
            String name,
            String url
    ) {

        ObjectNode item = objectMapper.createObjectNode();

        item.put("@type", "ListItem");
        item.put("position", position);
        item.put("name", name);
        item.put("item", url);

        return item;
    }

    private ArrayNode imageUrls(
            Product product,
            Collection<ProductImage> images
    ) {

        ArrayNode urls = objectMapper.createArrayNode();

        if (images != null) {

            for (ProductImage image : images) {

                if (urls.size() >= MAX_IMAGES) {
                    break;
                }

                if (image != null && hasText(image.getUrl())) {
                    urls.add(absolute(image.getUrl()));
                }
            }
        }

        if (urls.isEmpty() && hasText(product.getImageUrl())) {
            urls.add(absolute(product.getImageUrl()));
        }

        return urls;
    }

    private static String money(BigDecimal value) {

        if (value == null) {
            return "0";
        }

        return value
                .stripTrailingZeros()
                .toPlainString();
    }

    /**
     * Убирает HTML-теги и лишние пробелы: JSON-LD должен
     * содержать текст, а не разметку.
     */
    static String plainText(String value) {

        if (value == null) {
            return "";
        }

        String text = value
                .replaceAll("<[^>]+>", " ")
                .replace("&nbsp;", " ")
                .replace("&laquo;", "«")
                .replace("&raquo;", "»")
                .replace("&quot;", "\"")
                .replace("&amp;", "&")
                .replaceAll("\\s+", " ")
                .trim();

        if (text.length() > 300) {
            text = text.substring(0, 297).trim() + "…";
        }

        return text;
    }

    private String absolute(String path) {

        if (!hasText(path)) {
            return baseUrl + "/";
        }

        String value = path.trim();

        if (value.startsWith("http://") || value.startsWith("https://")) {
            return value;
        }

        return value.startsWith("/")
                ? baseUrl + value
                : baseUrl + "/" + value;
    }

    private SiteSettings readSettings() {

        SiteSettings settings = siteSettingsService.getSettings();

        return settings == null ? new SiteSettings() : settings;
    }

    private static boolean hasText(String value) {

        return value != null && !value.isBlank();
    }

    private static String stripTrailingSlashes(String value) {

        if (value == null || value.isBlank()) {
            return "";
        }

        return value.trim().replaceAll("/+$", "");
    }

    private String toJson(ObjectNode node) {

        try {

            return objectMapper
                    .writeValueAsString(node)
                    .replace("<", "\\u003C");

        } catch (JacksonException exception) {

            throw new IllegalStateException(
                    "Не удалось собрать JSON-LD",
                    exception
            );
        }
    }
}

