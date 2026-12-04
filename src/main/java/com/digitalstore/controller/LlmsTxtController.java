
package com.digitalstore.controller;

import com.digitalstore.entity.Category;
import com.digitalstore.entity.FaqItem;
import com.digitalstore.entity.InfoPage;
import com.digitalstore.entity.InfoPageSection;
import com.digitalstore.entity.MarketplaceLink;
import com.digitalstore.entity.Product;
import com.digitalstore.entity.ProductVariant;
import com.digitalstore.entity.SiteSettings;
import com.digitalstore.repository.ProductRepository;
import com.digitalstore.repository.ProductVariantRepository;
import com.digitalstore.service.CategoryService;
import com.digitalstore.service.FaqService;
import com.digitalstore.service.InfoPageService;
import com.digitalstore.service.MarketplaceService;
import com.digitalstore.service.SiteSettingsService;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * llms.txt — описание магазина для ИИ-сервисов.
 *
 * <p>Файл собирается из того же каталога и тех же FAQ,
 * что видят покупатели: цены берутся из активных тарифов,
 * ответы — из опубликованных записей админки. Ничего
 * не придумываем руками, поэтому описание не расходится
 * с сайтом после правок.</p>
 *
 * <p>{@code /llms.txt} — краткая версия (удобно для контекста
 * ответной модели), {@code /llms-full.txt} — расширенная,
 * со всеми тарифами по каждому товару.</p>
 */
@Controller
public class LlmsTxtController {

    // Сколько товаров перечислять в краткой версии файла
    private static final int INDEX_PRODUCT_LIMIT = 120;

    // Длина одного пункта каталога: длинные описания модели
    // всё равно обрезают, а файл должен оставаться компактным
    private static final int CATALOG_LINE_LIMIT = 160;

    private static final MediaType TEXT_UTF8 =
            new MediaType("text", "plain", StandardCharsets.UTF_8);

    private static final String SUMMARY =
            "REMAR — интернет-магазин цифровых товаров: подписки "
                    + "на сервисы и нейросети, лицензионные ключи "
                    + "и пополнения аккаунтов. Цена и срок тарифа "
                    + "видны до оплаты, платёж проходит на стороне "
                    + "PayAnyWay, статус заказа проверяется по номеру "
                    + "заказа и email, товар передаёт менеджер "
                    + "в Telegram или MAX.";

    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final CategoryService categoryService;
    private final SiteSettingsService siteSettingsService;
    private final FaqService faqService;
    private final InfoPageService infoPageService;
    private final MarketplaceService marketplaceService;
    private final String baseUrl;

    public LlmsTxtController(
            ProductRepository productRepository,
            ProductVariantRepository variantRepository,
            CategoryService categoryService,
            SiteSettingsService siteSettingsService,
            FaqService faqService,
            InfoPageService infoPageService,
            MarketplaceService marketplaceService,
            @Value("${app.site.base-url}") String baseUrl
    ) {
        this.productRepository = productRepository;
        this.variantRepository = variantRepository;
        this.categoryService = categoryService;
        this.siteSettingsService = siteSettingsService;
        this.faqService = faqService;
        this.infoPageService = infoPageService;
        this.marketplaceService = marketplaceService;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
    }

    @GetMapping(
            value = "/llms.txt",
            produces = "text/plain;charset=UTF-8"
    )
    @ResponseBody
    public ResponseEntity<String> llmsTxt() {
        return asText(build(false));
    }

    @GetMapping(
            value = "/llms-full.txt",
            produces = "text/plain;charset=UTF-8"
    )
    @ResponseBody
    public ResponseEntity<String> llmsFullTxt() {
        return asText(build(true));
    }

    private ResponseEntity<String> asText(String content) {
        return ResponseEntity.ok()
                .contentType(TEXT_UTF8)
                .body(content);
    }

    // ==========================================
    // СБОРКА ФАЙЛА
    // ==========================================

    private String build(boolean full) {

        List<Product> products = productRepository.findByPublishedTrue();
        List<Category> categories = categoryService.getAllCategories();

        Map<Long, BigDecimal> minimumPrices = minimumPrices(products);

        StringBuilder text = new StringBuilder();

        text.append("# REMAR — цифровые подписки, ключи "
                + "и пополнения\n\n");
        text.append("> ").append(SUMMARY).append("\n\n");

        appendCatalogSummary(text, products, categories, minimumPrices);
        appendFacts(text);
        appendCategories(text, categories, products);
        appendCatalog(text, products, minimumPrices, full);
        appendSteps(text);
        appendFaq(text);
        appendPages(text);
        appendContacts(text, siteSettingsService.getSettings());
        appendMarketplaces(text);

        return text.toString();
    }

    private void appendCatalogSummary(
            StringBuilder text,
            List<Product> products,
            List<Category> categories,
            Map<Long, BigDecimal> minimumPrices
    ) {

        if (products.isEmpty()) {

            text.append("Каталог пуст: товары появятся после "
                    + "публикации в админке.\n\n");

            return;
        }

        BigDecimal cheapest = null;

        for (BigDecimal price : minimumPrices.values()) {

            if (price == null) {
                continue;
            }

            if (cheapest == null || price.compareTo(cheapest) < 0) {
                cheapest = price;
            }
        }

        text.append("Каталог: ")
                .append(products.size())
                .append(" опубликованных товаров");

        if (!categories.isEmpty()) {
            text.append(" в ")
                    .append(categories.size())
                    .append(" категориях");
        }

        if (cheapest != null) {
            text.append(", минимальная цена — ").append(price(cheapest));
        }

        text.append(".\n\n");
    }

    private void appendFacts(StringBuilder text) {

        text.append("## Как устроен магазин\n\n");

        text.append("- Товары цифровые: подписки на сервисы и нейросети, "
                + "лицензионные ключи и пополнения аккаунтов. "
                + "Физической доставки нет.\n");
        text.append("- Цены указаны в рублях (RUB). Стоимость и срок "
                + "тарифа видны на странице товара до оплаты.\n");
        text.append("- Заказ оформляется с email покупателя, оплата "
                + "проходит на защищённой странице PayAnyWay.\n");
        text.append("- Данные карты вводятся только на стороне "
                + "платёжного сервиса, магазин их не получает.\n");
        text.append("- После подтверждения оплаты покупатель "
                + "связывается с менеджером в Telegram или MAX "
                + "по ссылке из заказа, менеджер выполняет заказ.\n");
        text.append("- Статус оплаты проверяется по номеру заказа "
                + "и email: ")
                .append(baseUrl)
                .append("/order-check\n");
        text.append("- Поддержка до и после покупки — в Telegram и MAX.\n");
        text.append("- Язык контента — русский, регион обслуживания — РФ.\n\n");
    }

    private void appendCategories(
            StringBuilder text,
            List<Category> categories,
            List<Product> products
    ) {

        if (categories.isEmpty()) {
            return;
        }

        Map<Long, Integer> counts = new HashMap<>();

        for (Product product : products) {

            Category category = product.getCategory();

            if (category == null || category.getId() == null) {
                continue;
            }

            counts.merge(category.getId(), 1, Integer::sum);
        }

        text.append("## Категории каталога\n\n");

        for (Category category : categories) {

            if (category.getSlug() == null
                    || category.getSlug().isBlank()) {
                continue;
            }

            text.append("- [")
                    .append(category.getName().trim())
                    .append("](")
                    .append(baseUrl)
                    .append("/?category=")
                    .append(category.getSlug())
                    .append(") — ")
                    .append(counts.getOrDefault(category.getId(), 0))
                    .append(" товаров\n");
        }

        text.append('\n');
    }

    private void appendCatalog(
            StringBuilder text,
            List<Product> products,
            Map<Long, BigDecimal> minimumPrices,
            boolean full
    ) {

        if (products.isEmpty()) {
            return;
        }

        text.append("## Каталог\n\n");

        int limit = full ? products.size() : INDEX_PRODUCT_LIMIT;

        if (products.size() > limit) {
            text.append("Показаны первые ").append(limit)
                    .append(" товаров из ").append(products.size())
                    .append(". Полный перечень адресов: ")
                    .append(baseUrl).append("/sitemap.xml\n\n");
        }

        int listed = 0;

        for (Product product : products) {

            if (listed >= limit) {
                break;
            }

            if (product.getSlug() == null || product.getSlug().isBlank()) {
                continue;
            }

            listed++;

            String name = product.getName() == null
                    ? "Товар"
                    : product.getName().trim();

            BigDecimal from = minimumPrices.get(product.getId());

            text.append("- [").append(name).append("](")
                    .append(baseUrl).append("/product/")
                    .append(product.getSlug()).append(")");

            if (from != null) {
                text.append(" — от ").append(price(from));
            } else {
                text.append(" — цена в карточке товара");
            }

            Category category = product.getCategory();

            if (category != null && category.getName() != null) {
                text.append(", ").append(category.getName().trim());
            }

            String description = plain(
                    product.getDescription(),
                    CATALOG_LINE_LIMIT
            );

            if (!description.isEmpty()) {
                text.append(": ").append(description);
            }

            text.append('\n');

            if (full) {
                appendVariants(text, product);
            }
        }

        text.append('\n');
    }

    /**
     * Тарифы товара — только в расширенной версии файла:
     * ИИ-сервису важно точно знать состав и цены.
     */
    private void appendVariants(StringBuilder text, Product product) {

        List<ProductVariant> variants =
                variantRepository.findByProductIdAndActiveTrue(
                        product.getId()
                );

        for (ProductVariant variant : variants) {

            if (variant.getName() == null
                    || variant.getName().isBlank()) {
                continue;
            }

            text.append("  - ").append(variant.getName().trim());

            if (variant.getPrice() != null) {
                text.append(" — ").append(price(variant.getPrice()));
            }

            text.append('\n');
        }
    }

    private void appendSteps(StringBuilder text) {

        text.append("## Как оформить заказ\n\n");

        text.append("1. Выбрать товар в каталоге: ")
                .append(baseUrl).append("/\n");
        text.append("2. На странице товара выбрать тариф и оформить заказ "
                + "с email покупателя.\n");
        text.append("3. Оплатить заказ на защищённой странице PayAnyWay.\n");
        text.append("4. Проверить статус оплаты по номеру заказа ")
                .append("и email: ").append(baseUrl)
                .append("/order-check\n");
        text.append("5. Связаться с менеджером в Telegram или MAX, "
                + "чтобы получить заказ.\n\n");
    }

    private void appendFaq(StringBuilder text) {

        if (faqService == null) {
            return;
        }

        List<FaqItem> items = faqService.getPublishedItems();

        if (items.isEmpty()) {
            return;
        }

        text.append("## Вопросы и ответы\n\n");

        for (FaqItem item : items) {

            text.append("### ")
                    .append(item.getQuestion())
                    .append("\n\n");

            text.append(item.getAnswerText()).append("\n\n");
        }
    }

    private void appendPages(StringBuilder text) {

        text.append("## Страницы\n\n");

        text.append("- [Каталог](").append(baseUrl).append("/)\n");
        text.append("- [Вопросы и ответы](")
                .append(baseUrl).append("/faq)\n");
        text.append("- [Помощь](")
                .append(baseUrl).append("/help)\n");
        text.append("- [Статьи](")
                .append(baseUrl).append("/articles)\n");
        text.append("- [О магазине](")
                .append(baseUrl).append("/about)\n");
        text.append("- [Проверка статуса заказа](")
                .append(baseUrl).append("/order-check)\n");
        text.append("- [Карта сайта](")
                .append(baseUrl).append("/sitemap.xml)\n");
        text.append("- [Описание с тарифами](")
                .append(baseUrl).append("/llms-full.txt)\n");

        appendInfoPages(text);

        text.append('\n');
    }

    /**
     * Опубликованные справки, статьи и документы магазина
     * отдельными пунктами: ИИ-сервис должен видеть адреса
     * материалов, а не только разделы.
     */
    private void appendInfoPages(StringBuilder text) {

        if (infoPageService == null) {
            return;
        }

        for (InfoPageSection section : List.of(
                InfoPageSection.HELP,
                InfoPageSection.ARTICLE,
                InfoPageSection.LEGAL
        )) {

            for (InfoPage page : infoPageService.getPublishedPages(section)) {

                text.append("- [")
                        .append(page.getTitle())
                        .append("](")
                        .append(baseUrl)
                        .append(page.getPublicPath())
                        .append(")\n");
            }
        }
    }

    /**
     * Маркетплейсы, где продавец представлен помимо сайта.
     */
    private void appendMarketplaces(StringBuilder text) {

        if (marketplaceService == null) {
            return;
        }

        List<MarketplaceLink> links = marketplaceService.getVisibleLinks();

        if (links.isEmpty()) {
            return;
        }

        text.append("## Где ещё купить\n\n");

        for (MarketplaceLink link : links) {

            text.append("- [")
                    .append(link.getName())
                    .append("](")
                    .append(link.getUrl())
                    .append(")\n");
        }

        text.append('\n');
    }

    private void appendContacts(
            StringBuilder text,
            SiteSettings settings
    ) {

        if (settings == null) {
            return;
        }

        boolean hasTelegram = settings.getTelegramUrl() != null
                && !settings.getTelegramUrl().isBlank();

        boolean hasMax = settings.getMaxUrl() != null
                && !settings.getMaxUrl().isBlank();

        if (!hasTelegram && !hasMax) {
            return;
        }

        text.append("## Контакты\n\n");

        if (hasTelegram) {
            text.append("- Telegram: ")
                    .append(settings.getTelegramUrl().trim())
                    .append('\n');
        }

        if (hasMax) {
            text.append("- MAX: ")
                    .append(settings.getMaxUrl().trim())
                    .append('\n');
        }

        text.append('\n');
    }

    // ==========================================
    // ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ
    // ==========================================

    /**
     * Минимальная цена каждого товара одним запросом к БД.
     */
    private Map<Long, BigDecimal> minimumPrices(List<Product> products) {

        Map<Long, BigDecimal> prices = new HashMap<>();

        List<Long> ids = products.stream()
                .map(Product::getId)
                .filter(id -> id != null)
                .toList();

        if (ids.isEmpty()) {
            return prices;
        }

        for (var stats : variantRepository.findStatsByProductIds(ids)) {

            if (stats.getProductId() != null
                    && stats.getMinActivePrice() != null) {

                prices.put(
                        stats.getProductId(),
                        stats.getMinActivePrice()
                );
            }
        }

        return prices;
    }

    private static String price(BigDecimal value) {

        BigDecimal normalized = value.stripTrailingZeros();

        String amount = normalized.scale() <= 0
                ? normalized.toBigInteger().toString()
                : normalized.setScale(2, RoundingMode.HALF_UP)
                        .toPlainString();

        return amount + " ₽";
    }

    /**
     * Очищает описание от HTML и обрезает по границе слова.
     */
    private static String plain(String value, int limit) {

        if (value == null || value.isBlank()) {
            return "";
        }

        String text = value
                .replaceAll("<[^>]+>", " ")
                .replace("&nbsp;", " ")
                .replace("&mdash;", "—")
                .replace("&laquo;", "«")
                .replace("&raquo;", "»")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&amp;", "&")
                .replaceAll("\\s+", " ")
                .trim();

        if (text.length() <= limit) {
            return text;
        }

        int end = text.lastIndexOf(' ', limit - 1);

        if (end <= 0) {
            end = limit - 1;
        }

        return text.substring(0, end).trim() + "…";
    }
}

