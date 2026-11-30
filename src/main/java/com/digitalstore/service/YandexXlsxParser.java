
package com.digitalstore.service;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Разбор выгрузки товаров из кабинета Яндекс.Маркета.
 *
 * <p>Кабинет отдаёт файл .xlsx: несколько служебных листов
 * и лист «Список товаров» с таблицей характеристик.
 * Зависимости на Apache POI нет, поэтому файл читается
 * штатными средствами — ZIP-контейнер и потоковый
 * XML-парсер (StAX). Читаются только нужные колонки:
 * название, изображения, описание, цена, категория и бренд.</p>
 */
public class YandexXlsxParser {

    private static final int MAX_IMAGE_URLS = 30;

    /**
     * Предел размера текста в XML при разборе XLSX: описание одного
     * товара бывает длиннее 100 000 символов, а JDK по умолчанию
     * обрывает чтение на этом размере.
     */
    private static final int MAX_TEXT_SIZE = 20_000_000;

    private static final String[] TEXT_LIMIT_PROPERTIES = {
            "jdk.xml.maxGeneralEntitySizeLimit",
            "http://www.oracle.com/xml/jaxp/properties/maxGeneralEntitySizeLimit",
            "jdk.xml.totalEntitySizeLimit",
            "http://www.oracle.com/xml/jaxp/properties/totalEntitySizeLimit"
    };

    /**
     * Один товар из файла Маркета.
     */
    public record YandexProduct(
            String sku,
            String name,
            List<String> imageUrls,
            String descriptionHtml,
            String marketCategory,
            String brand,
            BigDecimal price
    ) {
    }

    private record SheetRef(String name, String path) {
    }

    /**
     * Читает товары из первого листа с заголовком
     * «Название товара».
     *
     * @param xlsx        содержимое файла
     * @param maxProducts сколько товаров нужно прочитать
     */
    public List<YandexProduct> parse(byte[] xlsx, int maxProducts)
            throws IOException {

        Map<String, byte[]> entries = readEntries(xlsx);

        List<String> sharedStrings = readSharedStrings(
                entries.get("xl/sharedStrings.xml")
        );

        for (SheetRef sheet : readSheets(entries)) {

            byte[] sheetXml = entries.get(sheet.path());

            if (sheetXml == null) {
                continue;
            }

            List<YandexProduct> products = parseSheet(
                    sheetXml,
                    sharedStrings,
                    Math.max(1, maxProducts)
            );

            if (!products.isEmpty()) {
                return products;
            }
        }

        throw new IllegalArgumentException(
                "В файле не найден лист со списком товаров"
        );
    }


    // ==========================================
    // КОНТЕЙНЕР XLSX
    // ==========================================

    private static Map<String, byte[]> readEntries(byte[] xlsx)
            throws IOException {

        Map<String, byte[]> entries = new LinkedHashMap<>();

        try (ZipInputStream zip = new ZipInputStream(
                new ByteArrayInputStream(xlsx)
        )) {

            ZipEntry entry;

            while ((entry = zip.getNextEntry()) != null) {

                if (entry.isDirectory()) {
                    continue;
                }

                String name = entry.getName().replace('\\', '/');

                if (entries.containsKey(name)) {
                    continue;
                }

                entries.put(name, zip.readAllBytes());
            }
        }

        if (!entries.containsKey("xl/workbook.xml")) {
            throw new IllegalArgumentException(
                    "Файл не похож на выгрузку Excel (.xlsx)"
            );
        }

        return entries;
    }

    /**
     * Листы книги в порядке вкладок, скрытые пропускаются.
     */
    private static List<SheetRef> readSheets(
            Map<String, byte[]> entries
    ) throws IOException {

        Map<String, String> relationships = readRelationships(
                entries.get("xl/_rels/workbook.xml.rels")
        );

        List<SheetRef> sheets = new ArrayList<>();

        byte[] workbook = entries.get("xl/workbook.xml");

        if (workbook == null) {
            return sheets;
        }

        XMLStreamReader reader = newReader(workbook);

        try {
            while (reader.hasNext()) {

                if (reader.next() != XMLStreamConstants.START_ELEMENT) {
                    continue;
                }

                if (!"sheet".equals(reader.getLocalName())) {
                    continue;
                }

                String state = attribute(reader, "state");

                if ("hidden".equalsIgnoreCase(state)
                        || "veryHidden".equalsIgnoreCase(state)) {
                    continue;
                }

                String name = attribute(reader, "name");
                String relationId = relationAttribute(reader);

                if (name == null || relationId == null) {
                    continue;
                }

                String target = relationships.get(relationId);

                if (target == null) {
                    continue;
                }

                sheets.add(
                        new SheetRef(name, resolveSheetPath(target))
                );
            }
        } catch (XMLStreamException exception) {
            throw new IOException(
                    "Не удалось разобрать XLSX-файл",
                    exception
            );
        } finally {
            close(reader);
        }

        return sheets;
    }

    private static Map<String, String> readRelationships(byte[] xml)
            throws IOException {

        Map<String, String> relationships = new LinkedHashMap<>();

        if (xml == null) {
            return relationships;
        }

        XMLStreamReader reader = newReader(xml);

        try {
            while (reader.hasNext()) {

                if (reader.next() != XMLStreamConstants.START_ELEMENT) {
                    continue;
                }

                if (!"Relationship".equals(reader.getLocalName())) {
                    continue;
                }

                String id = attribute(reader, "Id");
                String target = attribute(reader, "Target");

                if (id != null && target != null) {
                    relationships.put(id, target);
                }
            }
        } catch (XMLStreamException exception) {
            throw new IOException(
                    "Не удалось разобрать XLSX-файл",
                    exception
            );
        } finally {
            close(reader);
        }

        return relationships;
    }

    private static String resolveSheetPath(String target) {

        String path = target.replace('\\', '/');

        if (path.startsWith("/")) {
            return path.substring(1);
        }

        if (path.startsWith("xl/")) {
            return path;
        }

        return "xl/" + path;
    }

    // ==========================================
    // ОБЩИЕ СТРОКИ
    // ==========================================

    private static List<String> readSharedStrings(byte[] xml)
            throws IOException {

        List<String> values = new ArrayList<>();

        if (xml == null) {
            return values;
        }

        XMLStreamReader reader = newReader(xml);

        StringBuilder current = null;
        boolean inText = false;
        boolean inPhonetic = false;

        try {
            while (reader.hasNext()) {

                int event = reader.next();

                if (event == XMLStreamConstants.START_ELEMENT) {

                    switch (reader.getLocalName()) {
                        case "si" -> current = new StringBuilder();
                        case "rPh" -> inPhonetic = true;
                        case "t" -> inText = true;
                        default -> {
                        }
                    }

                } else if (event == XMLStreamConstants.CHARACTERS
                        || event == XMLStreamConstants.CDATA) {

                    if (current != null && inText && !inPhonetic) {
                        current.append(reader.getText());
                    }

                } else if (event == XMLStreamConstants.END_ELEMENT) {

                    switch (reader.getLocalName()) {
                        case "t" -> inText = false;
                        case "rPh" -> inPhonetic = false;
                        case "si" -> {
                            values.add(
                                    current == null
                                            ? ""
                                            : current.toString()
                            );
                            current = null;
                        }
                        default -> {
                        }
                    }
                }
            }
        } catch (XMLStreamException exception) {
            throw new IOException(
                    "Не удалось разобрать XLSX-файл",
                    exception
            );
        } finally {
            close(reader);
        }

        return values;
    }

    // ==========================================
    // XML-ХЕЛПЕРЫ
    // ==========================================

    private static XMLStreamReader newReader(byte[] xml)
            throws IOException {

        XMLInputFactory factory = XMLInputFactory.newInstance();

        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(
                XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES,
                false
        );
        factory.setProperty(
                XMLInputFactory.IS_COALESCING,
                Boolean.TRUE
        );

        relaxTextLimits(factory);

        try {
            return factory.createXMLStreamReader(
                    new ByteArrayInputStream(xml)
            );
        } catch (XMLStreamException exception) {
            throw new IOException(
                    "Не удалось разобрать XLSX-файл",
                    exception
            );
        }
    }

    /**
     * Снимает лимиты JDK на размер текста в XML: описание одного
     * товара бывает больше 100 000 символов, и начиная с JDK 17
     * разбор падал с «exceeds the limit set by
     * jdk.xml.maxGeneralEntitySizeLimit». Лимит не отключается
     * полностью — остаётся защита от «бомб» в разы больше строки.
     */
    private static void relaxTextLimits(XMLInputFactory factory) {

        for (String name : TEXT_LIMIT_PROPERTIES) {

            try {
                factory.setProperty(name, MAX_TEXT_SIZE);
            } catch (IllegalArgumentException ignored) {
                // реализация StAX не знает такого свойства
            }
        }
    }

    private static void close(XMLStreamReader reader) {

        try {
            reader.close();
        } catch (XMLStreamException ignored) {
            // поток только для чтения, закрытие не критично
        }
    }

    private static String attribute(XMLStreamReader reader, String name) {

        String value = reader.getAttributeValue(null, name);

        if (value != null) {
            return value;
        }

        for (int index = 0;
             index < reader.getAttributeCount();
             index++) {

            if (name.equals(reader.getAttributeLocalName(index))) {
                return reader.getAttributeValue(index);
            }
        }

        return null;
    }

    /**
     * Идентификатор связи листа: атрибут r:id.
     */
    private static String relationAttribute(XMLStreamReader reader) {

        for (int index = 0;
             index < reader.getAttributeCount();
             index++) {

            if (!"id".equals(reader.getAttributeLocalName(index))) {
                continue;
            }

            String prefix = reader.getAttributePrefix(index);

            if (prefix == null || prefix.isBlank()
                    || "r".equals(prefix)) {
                return reader.getAttributeValue(index);
            }
        }

        return attribute(reader, "r:id");
    }

    // ==========================================
    // ЛИСТ С ТОВАРАМИ
    // ==========================================

    private static List<YandexProduct> parseSheet(
            byte[] sheetXml,
            List<String> sharedStrings,
            int maxProducts
    ) throws IOException {

        List<YandexProduct> products = new ArrayList<>();

        Map<String, String> headerToColumn = null;

        XMLStreamReader reader = newReader(sheetXml);

        Map<String, String> row = null;
        StringBuilder cellText = null;
        String cellReference = null;
        String cellType = "n";
        boolean inValue = false;
        boolean inText = false;
        boolean inPhonetic = false;

        try {
            while (reader.hasNext()) {

                int event = reader.next();

                if (event == XMLStreamConstants.START_ELEMENT) {

                    switch (reader.getLocalName()) {
                        case "row" -> row = new LinkedHashMap<>();
                        case "c" -> {
                            cellReference = attribute(reader, "r");
                            String type = attribute(reader, "t");
                            cellType = type == null ? "n" : type;
                            cellText = new StringBuilder();
                        }
                        case "v" -> inValue = true;
                        case "t" -> inText = true;
                        case "rPh" -> inPhonetic = true;
                        default -> {
                        }
                    }
                    continue;
                }

                if (event == XMLStreamConstants.CHARACTERS
                        || event == XMLStreamConstants.CDATA) {

                    if (cellText != null
                            && (inValue || (inText && !inPhonetic))) {
                        cellText.append(reader.getText());
                    }
                    continue;
                }

                if (event != XMLStreamConstants.END_ELEMENT) {
                    continue;
                }

                switch (reader.getLocalName()) {
                    case "v" -> inValue = false;
                    case "t" -> inText = false;
                    case "rPh" -> inPhonetic = false;

                    case "c" -> {
                        if (row != null && cellText != null) {

                            String value = resolveCell(
                                    cellType,
                                    cellText.toString(),
                                    sharedStrings
                            );

                            if (!value.isBlank()) {
                                row.put(columnOf(cellReference), value);
                            }
                        }

                        cellText = null;
                    }

                    case "row" -> {
                        if (row == null) {
                            break;
                        }

                        if (headerToColumn == null) {
                            headerToColumn = detectHeader(row);
                        } else {
                            YandexProduct product = toProduct(
                                    row,
                                    headerToColumn
                            );

                            if (product != null) {
                                products.add(product);
                            }
                        }

                        row = null;

                        if (products.size() >= maxProducts) {
                            return products;
                        }
                    }

                    default -> {
                    }
                }
            }
        } catch (XMLStreamException exception) {
            throw new IOException(
                    "Не удалось разобрать лист с товарами",
                    exception
            );
        } finally {
            close(reader);
        }

        return products;
    }

    /**
     * Строка заголовков: колонка → название характеристики.
     */
    private static Map<String, String> detectHeader(
            Map<String, String> row
    ) {

        boolean isHeader = row.values().stream()
                .anyMatch(value -> normalizeHeader(value)
                        .startsWith("Название товара"));

        if (!isHeader) {
            return null;
        }

        Map<String, String> headerToColumn = new LinkedHashMap<>();

        row.forEach((column, value) -> headerToColumn.putIfAbsent(
                normalizeHeader(value),
                column
        ));

        return headerToColumn;
    }

    /**
     * Превращает строку таблицы в товар.
     * Служебные и пустые строки пропускаются.
     */
    private static YandexProduct toProduct(
            Map<String, String> row,
            Map<String, String> headerToColumn
    ) {

        String name = HtmlSanitizer.collapseSpaces(
                value(row, headerToColumn, "Название товара")
        );

        if (name.isEmpty() || name.startsWith("Значение поля")) {
            return null;
        }

        String archived = HtmlSanitizer.collapseSpaces(
                value(row, headerToColumn, "В архиве")
        );

        if (isArchived(archived)) {
            return null;
        }

        BigDecimal price = parsePrice(
                value(row, headerToColumn, "Цена")
        );

        if (price == null) {
            return null;
        }

        String description = value(
                row,
                headerToColumn,
                "Описание товара"
        );

        List<String> imageUrls = splitUrls(
                value(row, headerToColumn, "Ссылка на изображение")
        );

        String marketCategory = HtmlSanitizer.collapseSpaces(
                value(row, headerToColumn, "Категория на Маркете")
        );

        String brand = HtmlSanitizer.collapseSpaces(
                value(row, headerToColumn, "Бренд")
        );

        String sku = HtmlSanitizer.collapseSpaces(
                value(row, headerToColumn, "Ваш SKU")
        );

        return new YandexProduct(
                sku,
                name,
                imageUrls,
                description,
                marketCategory,
                brand,
                price
        );
    }

    /**
     * Помечен ли товар в выгрузке архивным: архивные товары
     * в каталог не переносятся.
     *
     * <p>Маркет пишет в колонке «В архиве» «да» или «нет», пустая
     * клетка значит «не в архиве». В выгрузках встречаются и другие
     * пометки, поэтому архивом считается любое подтверждение
     * («да», «yes», «true», «1», «архив»), а не только «да».</p>
     */
    static boolean isArchived(String raw) {

        String value = raw == null
                ? ""
                : raw.trim().toLowerCase(Locale.ROOT);

        if (value.isEmpty()) {
            return false;
        }

        return switch (value) {
            case "да", "yes", "true", "1", "истина", "архив" -> true;
            default -> value.startsWith("в архиве");
        };
    }

    /**
     * Значение колонки по названию характеристики.
     * Сначала ищется точное совпадение, затем по префиксу.
     */
    private static String value(
            Map<String, String> row,
            Map<String, String> headerToColumn,
            String... prefixes
    ) {

        for (String prefix : prefixes) {

            for (Map.Entry<String, String> header
                    : headerToColumn.entrySet()) {

                if (!header.getKey().equals(prefix)) {
                    continue;
                }

                String value = row.get(header.getValue());

                if (value != null && !value.isBlank()) {
                    return value;
                }
            }
        }

        for (String prefix : prefixes) {

            for (Map.Entry<String, String> header
                    : headerToColumn.entrySet()) {

                if (!header.getKey().startsWith(prefix)) {
                    continue;
                }

                String value = row.get(header.getValue());

                if (value != null && !value.isBlank()) {
                    return value;
                }
            }
        }

        return "";
    }

    private static String normalizeHeader(String header) {

        String value = HtmlSanitizer.collapseSpaces(
                header == null ? "" : header
        );

        while (value.endsWith("*")) {
            value = value.substring(0, value.length() - 1).trim();
        }

        return value;
    }

    private static String columnOf(String cellReference) {

        if (cellReference == null) {
            return "";
        }

        StringBuilder column = new StringBuilder();

        for (char symbol : cellReference.toCharArray()) {

            if (!Character.isLetter(symbol)) {
                break;
            }

            column.append(Character.toUpperCase(symbol));
        }

        return column.toString();
    }

    private static String resolveCell(
            String type,
            String raw,
            List<String> sharedStrings
    ) {

        String value = raw == null ? "" : raw;

        if (!"s".equals(type)) {
            return value;
        }

        try {
            int index = Integer.parseInt(value.trim());

            if (index < 0 || index >= sharedStrings.size()) {
                return "";
            }

            return sharedStrings.get(index);

        } catch (NumberFormatException exception) {
            return "";
        }
    }

    private static BigDecimal parsePrice(String raw) {

        String cleaned = HtmlSanitizer.collapseSpaces(raw)
                .replace(" ", "")
                .replace(",", ".")
                .replaceAll("[^0-9.]", "");

        if (cleaned.isEmpty()) {
            return null;
        }

        try {
            BigDecimal price = new BigDecimal(cleaned)
                    .setScale(2, RoundingMode.HALF_UP);

            return price.compareTo(BigDecimal.ZERO) > 0
                    ? price
                    : null;

        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static List<String> splitUrls(String raw) {

        List<String> urls = new ArrayList<>();

        for (String part : raw.split(",")) {

            String url = part.trim();

            if (url.isEmpty()) {
                continue;
            }

            if (!url.startsWith("http://")
                    && !url.startsWith("https://")) {
                continue;
            }

            if (!urls.contains(url)) {
                urls.add(url);
            }

            if (urls.size() >= MAX_IMAGE_URLS) {
                break;
            }
        }

        return urls;
    }
}
