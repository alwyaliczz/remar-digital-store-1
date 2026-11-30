
package com.digitalstore.service;

import com.digitalstore.dto.YandexImportResult;
import com.digitalstore.dto.YandexImportSummary;
import com.digitalstore.entity.Category;
import com.digitalstore.entity.Product;
import com.digitalstore.repository.CategoryRepository;
import com.digitalstore.repository.ProductRepository;
import com.digitalstore.service.YandexXlsxParser.YandexProduct;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Импорт карточек из выгрузки кабинета Яндекс.Маркета.
 *
 * <p>У Маркета карточка содержит десятки характеристик,
 * а в нашем конструкторе товар — это название, короткое
 * и подробное описание, галерея и тарифы. Импорт
 * «подгоняет» данные выгрузки под эту модель:</p>
 *
 * <ul>
 *   <li>название переносится как есть (с сокращением до лимита);</li>
 *   <li>подробное описание очищается до простого HTML;</li>
 *   <li>краткое описание и SEO-блок собираются по шаблону
 *       из типа товара, сервиса и фразы описания;</li>
 *   <li>категория подбирается по правилам импорта
 *       (см. {@link ImportCategoryResolver});</li>
 *   <li>товары из архива и строки с ценой 50 ₽ и ниже
 *       в каталог не переносятся;</li>
 *   <li>все фото карточки скачиваются, уменьшаются
 *       и попадают в галерею товара;</li>
 *   <li>цена создаёт тариф «Стандарт».</li>
 * </ul>
 */
@Service
public class YandexImportService {

    private static final Logger LOGGER =
            LoggerFactory.getLogger(YandexImportService.class);

    private static final long MAX_FILE_SIZE = 6 * 1024 * 1024;

    private static final int MAX_LIMIT = 50;

    // За один запуск просматривается вся выгрузка, чтобы карточка
    // собралась целиком: уровни и периоды одного товара стоят
    // в выгрузке вперемешку с другими строками, и на обрезанном
    // начале файла «ChatGPT Pro» или «Syntx AI Vip» остались бы
    // отдельными карточками. Сколько карточек создать за запуск,
    // ограничивает MAX_LIMIT, а размер файла — MAX_FILE_SIZE.
    private static final int MAX_SCAN_ROWS = 2000;

    private static final int SLUG_LENGTH = 200;

    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
                    + "AppleWebKit/537.36 (KHTML, like Gecko) "
                    + "Chrome/124.0 Safari/537.36";

    private final YandexXlsxParser parser = new YandexXlsxParser();

    private final ProductImageService productImageService;
    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final ImportCategoryResolver categoryResolver;
    private final YandexProductWriter productWriter;

    private final HttpClient httpClient;

    public YandexImportService(
            ProductImageService productImageService,
            ProductRepository productRepository,
            CategoryRepository categoryRepository,
            ImportCategoryResolver categoryResolver,
            YandexProductWriter productWriter
    ) {
        this.productImageService = productImageService;
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.categoryResolver = categoryResolver;
        this.productWriter = productWriter;

        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    /**
     * Импортирует до {@code limit} новых карточек из файла.
     *
     * <p>Строки, которые отличаются только условиями лицензии,
     * собираются в одну карточку с тарифами. Карточки, которые уже
     * есть в каталоге, повторно не создаются: в них добавляются
     * новые тарифы и обновляются изменившиеся цены — поэтому одну
     * и ту же выгрузку можно загружать сколько угодно раз.</p>
     *
     * @param file         выгрузка .xlsx из кабинета Маркета
     * @param categoryId   категория каталога по умолчанию
     * @param limit        сколько новых карточек создать
     * @param publish      публиковать созданные товары сразу
     * @param autoCategory распределять карточки по категориям
     *                     автоматически (по типу товара)
     * @param groupTariffs склеивать одинаковые товары
     *                     в одну карточку с тарифами
     */
    public YandexImportSummary importProducts(
            MultipartFile file,
            Long categoryId,
            int limit,
            boolean publish,
            boolean autoCategory,
            boolean groupTariffs
    ) throws IOException {

        byte[] content = readFile(file);

        int requested = Math.min(
                Math.max(limit, 1),
                MAX_LIMIT
        );

        List<YandexProduct> parsed = parser.parse(
                content,
                MAX_SCAN_ROWS
        );

        // Строки за 50 ₽ и дешевле — пробные тарифы продавца,
        // в каталог они не переносятся (см. {@link ImportPolicy}).
        List<YandexProduct> rows = ImportPolicy.importable(parsed);

        if (rows.size() < parsed.size()) {

            LOGGER.info(
                    "Пропущено строк с ценой не выше {} ₽: {}",
                    ImportPolicy.MIN_PRICE,
                    parsed.size() - rows.size()
            );
        }

        Category category = categoryRepository
                .findById(categoryId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Категория не найдена"
                ));

        Map<String, Long> existing = existingProducts();

        List<ProductGroupFactory.Group> groups = groupTariffs
                ? ProductGroupFactory.group(rows)
                : ProductGroupFactory.eachAsGroup(rows);

        List<YandexImportResult> results = new ArrayList<>();

        int created = 0;
        int updated = 0;
        int skipped = 0;
        int failed = 0;

        for (ProductGroupFactory.Group group : groups) {

            if (created >= requested) {
                break;
            }

            Long existingId = existing.get(
                    ProductNameKey.of(group.name())
            );

            YandexImportResult result = existingId == null
                    ? createGroup(
                            group,
                            category,
                            publish,
                            autoCategory,
                            existing
                    )
                    : appendGroup(
                            group,
                            existingId,
                            category,
                            autoCategory
                    );

            if (result == null) {
                // Карточка уже есть, менять нечего.
                skipped++;
                continue;
            }

            results.add(result);

            switch (result.getStatus()) {

                case "created" -> created++;
                case "updated" -> updated++;
                case "failed" -> failed++;
                default -> {
                }
            }
        }

        return new YandexImportSummary(
                category.getName(),
                autoCategory,
                groupTariffs,
                requested,
                created,
                updated,
                skipped,
                failed,
                results
        );
    }

    /**
     * Названия и идентификаторы уже созданных карточек.
     */
    private Map<String, Long> existingProducts() {

        Map<String, Long> existing = new HashMap<>();

        for (ProductRepository.ProductNameView product
                : productRepository.findAllNames()) {

            existing.putIfAbsent(
                    ProductNameKey.of(product.getName()),
                    product.getId()
            );
        }

        return existing;
    }

    /**
     * Категория строки: либо выбранная в форме,
     * либо подобранная по типу товара.
     */
    private Category resolveCategory(
            YandexProduct row,
            Category fallback,
            boolean autoCategory
    ) {

        return autoCategory
                ? categoryResolver.resolve(row, fallback)
                : fallback;
    }


    // ==========================================
    // ОДНА КАРТОЧКА
    // ==========================================

    private YandexImportResult createGroup(
            ProductGroupFactory.Group group,
            Category fallback,
            boolean publish,
            boolean autoCategory,
            Map<String, Long> existing
    ) {

        YandexProduct base = group.base();

        String name = group.name().trim();

        Category category = resolveCategory(
                base,
                fallback,
                autoCategory
        );

        String descriptionContent = HtmlSanitizer.sanitize(
                base.descriptionHtml()
        );

        ProductCopyFactory.Copy copy = ProductCopyFactory.build(
                name,
                base.marketCategory(),
                base.brand(),
                group.minPrice(),
                group.tariffs().size() > 1,
                base.descriptionHtml(),
                category.getName()
        );

        String shortDescription = copy.shortDescription();

        if (shortDescription == null || shortDescription.isBlank()) {
            shortDescription = name;
        }

        List<String> imageUrls = downloadImages(base.imageUrls());

        boolean publishNow = publish && !imageUrls.isEmpty();

        YandexProductWriter.ImportedProduct imported =
                new YandexProductWriter.ImportedProduct(
                        category.getId(),
                        name,
                        uniqueSlug(name),
                        shortDescription,
                        descriptionContent,
                        copy.seoTitle(),
                        copy.seoDescription(),
                        imageUrls,
                        variants(group),
                        publishNow
                );

        try {

            Product product = productWriter.save(imported);

            existing.put(ProductNameKey.of(name), product.getId());

            return new YandexImportResult(
                    name,
                    category.getName(),
                    "created",
                    product.getId(),
                    imageUrls.size(),
                    describeCreated(
                            imageUrls.size(),
                            publishNow,
                            group.tariffs().size()
                    ),
                    group.tariffs().size(),
                    group.tariffs().size()
            );

        } catch (RuntimeException exception) {

            imageUrls.forEach(productImageService::delete);

            LOGGER.warn(
                    "Не удалось импортировать товар «{}»: {}",
                    name,
                    exception.getMessage()
            );

            return new YandexImportResult(
                    name,
                    category.getName(),
                    "failed",
                    null,
                    0,
                    "Не удалось сохранить товар: "
                            + exception.getMessage(),
                    group.tariffs().size(),
                    0
            );
        }
    }

    /**
     * Дополняет уже существующую карточку тарифами из выгрузки.
     * Возвращает {@code null}, если менять нечего: так повторный
     * импорт той же выгрузки не плодит дубли.
     */
    private YandexImportResult appendGroup(
            ProductGroupFactory.Group group,
            Long productId,
            Category fallback,
            boolean autoCategory
    ) {

        Category resolved = resolveCategory(
                group.base(),
                fallback,
                autoCategory
        );

        String categoryName = resolved.getName();

        YandexProductWriter.AppendResult appended;

        try {

            appended = productWriter.append(productId, variants(group));

        } catch (RuntimeException exception) {

            LOGGER.warn(
                    "Не удалось дополнить карточку «{}»: {}",
                    group.name(),
                    exception.getMessage()
            );

            return new YandexImportResult(
                    group.name(),
                    categoryName,
                    "failed",
                    productId,
                    0,
                    "Не удалось добавить тарифы: "
                            + exception.getMessage(),
                    group.tariffs().size(),
                    0
            );
        }

        if (!appended.hasChanges()) {
            return null;
        }

        return new YandexImportResult(
                group.name(),
                categoryName,
                "updated",
                productId,
                0,
                describeAppended(appended),
                group.tariffs().size(),
                appended.added()
        );
    }

    private static List<YandexProductWriter.ImportedVariant> variants(
            ProductGroupFactory.Group group
    ) {

        List<YandexProductWriter.ImportedVariant> variants =
                new ArrayList<>();

        for (ProductGroupFactory.Tariff tariff : group.tariffs()) {

            variants.add(new YandexProductWriter.ImportedVariant(
                    tariff.name(),
                    tariff.price()
            ));
        }

        return variants;
    }

    private static String describeCreated(
            int imageCount,
            boolean published,
            int tariffCount
    ) {

        String tariffs = tariffCount == 1
                ? ""
                : ", тарифов: " + tariffCount;

        if (imageCount == 0) {
            return "Фото не загрузились — товар создан черновиком"
                    + tariffs;
        }

        return published
                ? "Опубликован сразу" + tariffs
                : "Создан черновик, фото: " + imageCount + tariffs;
    }

    private static String describeAppended(
            YandexProductWriter.AppendResult appended
    ) {

        StringBuilder message = new StringBuilder();

        if (appended.added() > 0) {
            message.append("Добавлено тарифов: ")
                    .append(appended.added());
        }

        if (appended.priceUpdated() > 0) {

            if (!message.isEmpty()) {
                message.append(", ");
            }

            message.append("обновлено цен: ")
                    .append(appended.priceUpdated());
        }

        return message.toString();
    }


    // ==========================================
    // ФАЙЛ ВЫГРУЗКИ
    // ==========================================

    private static byte[] readFile(MultipartFile file) throws IOException {

        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Выберите файл выгрузки .xlsx"
            );
        }

        String filename = file.getOriginalFilename() == null
                ? ""
                : file.getOriginalFilename().toLowerCase(Locale.ROOT);

        if (!filename.endsWith(".xlsx")) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Поддерживается только .xlsx — выгрузка "
                            + "из кабинета Яндекс.Маркета"
            );
        }

        if (file.getSize() > MAX_FILE_SIZE) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Файл больше 6 МБ"
            );
        }

        return file.getBytes();
    }

    // ==========================================
    // ИЗОБРАЖЕНИЯ
    // ==========================================

    /**
     * Скачивает все фото карточки. Недоступные ссылки
     * пропускаются: товар всё равно можно перенести,
     * фото добавятся позже вручную.
     */
    private List<String> downloadImages(List<String> urls) {

        List<String> saved = new ArrayList<>();

        if (urls == null) {
            return saved;
        }

        for (String url : urls) {

            if (!isAllowedImageUrl(url)) {
                continue;
            }

            try {

                saved.add(
                        productImageService.saveImported(download(url))
                );

            } catch (Exception exception) {

                LOGGER.debug(
                        "Не удалось скачать изображение {}: {}",
                        url,
                        exception.getMessage()
                );
            }
        }

        return saved;
    }

    private byte[] download(String url)
            throws IOException, InterruptedException {

        HttpRequest request = HttpRequest
                .newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(30))
                .header("User-Agent", USER_AGENT)
                .header("Accept", "image/*,*/*;q=0.8")
                .GET()
                .build();

        HttpResponse<byte[]> response = httpClient.send(
                request,
                HttpResponse.BodyHandlers.ofByteArray()
        );

        if (response.statusCode() != 200) {
            throw new IOException(
                    "сервер вернул HTTP " + response.statusCode()
            );
        }

        return response.body();
    }

    /**
     * Разрешает только публичные http(s)-адреса,
     * чтобы импорт нельзя было использовать для
     * запросов во внутреннюю сеть.
     */
    private static boolean isAllowedImageUrl(String url) {

        if (url == null || url.isBlank()) {
            return false;
        }

        URI uri;

        try {
            uri = URI.create(url.trim());
        } catch (IllegalArgumentException exception) {
            return false;
        }

        String scheme = uri.getScheme();
        String host = uri.getHost();

        if (scheme == null || host == null) {
            return false;
        }

        if (!"http".equalsIgnoreCase(scheme)
                && !"https".equalsIgnoreCase(scheme)) {
            return false;
        }

        String normalized = host.toLowerCase(Locale.ROOT);

        if (normalized.equals("localhost")
                || normalized.endsWith(".localhost")
                || normalized.equals("::1")
                || normalized.startsWith("127.")
                || normalized.startsWith("10.")
                || normalized.startsWith("192.168.")
                || normalized.startsWith("169.254.")) {
            return false;
        }

        return !isPrivate172(normalized);
    }

    private static boolean isPrivate172(String host) {

        if (!host.startsWith("172.")) {
            return false;
        }

        int end = host.indexOf('.', 4);

        if (end < 0) {
            return true;
        }

        try {
            int octet = Integer.parseInt(host.substring(4, end));
            return octet >= 16 && octet <= 31;
        } catch (NumberFormatException exception) {
            return true;
        }
    }

    // ==========================================
    // АДРЕС СТРАНИЦЫ ТОВАРА
    // ==========================================

    private String uniqueSlug(String name) {

        String base = slugify(name);

        String candidate = base;

        int suffix = 2;

        while (productRepository.existsBySlug(candidate)) {

            candidate = base + "-" + suffix++;

            if (suffix > 100) {
                candidate = base + "-" + System.nanoTime();
                break;
            }
        }

        return candidate;
    }

    private static String slugify(String name) {

        String slug = transliterate(name)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");

        if (slug.length() > SLUG_LENGTH) {
            slug = slug.substring(0, SLUG_LENGTH)
                    .replaceAll("-+$", "");
        }

        return slug.isBlank() ? "tovar" : slug;
    }

    private static String transliterate(String value) {

        StringBuilder result = new StringBuilder(value.length());

        for (char symbol : value.toLowerCase(Locale.ROOT).toCharArray()) {

            result.append(switch (symbol) {
                case 'а' -> "a";
                case 'б' -> "b";
                case 'в' -> "v";
                case 'г' -> "g";
                case 'д' -> "d";
                case 'е', 'ё' -> "e";
                case 'ж' -> "zh";
                case 'з' -> "z";
                case 'и' -> "i";
                case 'й' -> "y";
                case 'к' -> "k";
                case 'л' -> "l";
                case 'м' -> "m";
                case 'н' -> "n";
                case 'о' -> "o";
                case 'п' -> "p";
                case 'р' -> "r";
                case 'с' -> "s";
                case 'т' -> "t";
                case 'у' -> "u";
                case 'ф' -> "f";
                case 'х' -> "h";
                case 'ц' -> "c";
                case 'ч' -> "ch";
                case 'ш' -> "sh";
                case 'щ' -> "sch";
                case 'ъ', 'ь' -> "";
                case 'ы' -> "y";
                case 'э' -> "e";
                case 'ю' -> "yu";
                case 'я' -> "ya";
                default -> String.valueOf(symbol);
            });
        }

        return result.toString();
    }
}
