
package com.digitalstore.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Тексты карточки, которые собираются по шаблону при импорте.
 *
 * <p>Краткое описание и SEO-блок не копируют абзац выгрузки
 * Маркета, а собираются из типа товара, названия сервиса,
 * цены и одной содержательной фразы описания. Благодаря этому
 * карточки одного сервиса выглядят единообразно, а SEO-заголовок
 * и SEO-описание не дублируют друг друга и короткое описание.</p>
 *
 * <p>Шаблоны:</p>
 *
 * <ul>
 *   <li>краткое описание — {@code Тип «Сервис» — фраза};</li>
 *   <li>SEO-заголовок — {@code Купить Название — тип в REMAR};</li>
 *   <li>SEO-описание — {@code Тип «Сервис» — цена ₽. Фраза.
 *       Купить в каталоге «Категория».}</li>
 * </ul>
 */
public final class ProductCopyFactory {

    private static final int SHORT_DESCRIPTION_LENGTH = 180;

    private static final int SEO_TITLE_LENGTH = 120;

    private static final int SEO_DESCRIPTION_LENGTH = 160;

    private static final int MIN_SENTENCE_LENGTH = 25;

    private static final int MAX_SERVICE_WORDS = 3;

    private static final Pattern PARENTHESES = Pattern.compile("\\([^)]*\\)");

    private static final Pattern SENTENCES = Pattern.compile("(?<=[.!?])\\s+");

    private static final Pattern SPACES = Pattern.compile("\\s+");

    /**
     * Пробел перед знаком препинания: после удаления скобок
     * в тексте остаётся «с компьютера , которая».
     */
    private static final Pattern SPACES_BEFORE_PUNCTUATION = Pattern.compile(
            "\\s+([,.;:!?])"
    );

    /**
     * Тире, которым заголовок описания отделён от текста:
     * «iMazing — полный контроль над iPhone».
     */
    private static final String DASHES = "—–-";

    /**
     * Первые слова названий, которые после «Купить» стоят
     * в винительном падеже: «Купить подписку Kling Ai».
     */
    private static final Map<String, String> ACCUSATIVE = Map.of(
            "подписка", "подписку",
            "программа", "программу",
            "карта", "карту",
            "лицензия", "лицензию",
            "пополнение", "пополнение",
            "ключ", "ключ",
            "код", "код"
    );

    private static final Pattern LATIN_TOKEN = Pattern.compile(
            "[A-Za-z0-9][A-Za-z0-9&+.'-]*"
    );

    /**
     * Служебные начала фраз выгрузки: продавец описывает
     * условия активации, а не сам товар.
     */
    /**
     * Рекламные зачины описаний Маркета: «Хотите больше
     * возможностей?», «Если вы ищете…». В коротком описании
     * они занимают место без пользы.
     */
    private static final List<String> HOOK_PREFIXES = List.of(
            "хотите",
            "устали",
            "надоел",
            "представьте",
            "мечтаете",
            "ищете",
            "готовы",
            "теперь вы",
            "больше не",
            "забудьте",
            "в мире",
            "в современном",
            "не секрет",
            "каждый ",
            "многие ",
            "давайте",
            "когда речь",
            "сегодня ",
            "с новой",
            "с этим"
    );

    private static final List<String> SKIP_PREFIXES = List.of(
            "мы онлайн",
            "обратите",
            "после оплаты",
            "актуальн",
            "уточняйте",
            "если ",
            "внимание",
            "важно",
            "перед покупкой"
    );

    private ProductCopyFactory() {
    }

    /**
     * Готовые тексты карточки.
     */
    public record Copy(
            String shortDescription,
            String seoTitle,
            String seoDescription
    ) {
    }

    /**
     * Собирает тексты по данным строки выгрузки.
     *
     * @param name            название товара из Маркета
     * @param marketCategory  путь категории Маркета
     * @param brand           бренд из выгрузки
     * @param price           цена товара (минимальная из тарифов)
     * @param fromPrice       показывать цену как «от N ₽»
     * @param descriptionHtml подробное описание (HTML)
     * @param categoryName    категория нашего каталога
     */
    public static Copy build(
            String name,
            String marketCategory,
            String brand,
            BigDecimal price,
            boolean fromPrice,
            String descriptionHtml,
            String categoryName
    ) {

        String productName = name == null ? "" : name.trim();
        String market = marketCategory == null ? "" : marketCategory;

        String nameLower = productName.toLowerCase(Locale.ROOT);
        String marketLower = market.toLowerCase(Locale.ROOT);

        String type = typeLabel(nameLower, marketLower);
        String service = serviceName(productName, brand);
        String feature = feature(descriptionHtml, service, productName);

        return new Copy(
                shortDescription(type, service, feature, productName),
                seoTitle(productName, type),
                seoDescription(
                        type,
                        service,
                        feature,
                        price,
                        fromPrice,
                        categoryName,
                        productName
                )
        );
    }

    // ==========================================
    // ТИП ТОВАРА
    // ==========================================

    /**
     * Тип товара. Сначала по названию: категория Маркета часто стоит
     * «по умолчанию» и врёт — «iMazing ключ активации» лежит
     * в «Игровой валюте», и раньше карточка получала тип «Игровая
     * валюта». Категория Маркета используется, только если
     * по названию тип не определить.
     */
    private static String typeLabel(String nameLower, String marketLower) {

        if (containsAny(
                nameLower,
                "пополнени", "top up", "topup", "recharge"
        )) {

            return containsAny(nameLower, "подписк", "subscription")
                    ? "Пополнение подписки"
                    : "Пополнение баланса";
        }

        if (containsAny(nameLower, "подписк", "subscription")) {
            return "Подписка на сервис";
        }

        boolean game = isGame(nameLower);

        if (game && containsAny(nameLower, "набор", "pack", "bundle")) {
            return "Игровой набор";
        }

        if (game && containsAny(nameLower, "карт", "card")) {
            return "Подарочная карта";
        }

        if (containsAny(
                nameLower,
                "ключ", "key", "лицензи", "licen", "активац"
        )) {
            return "Ключ активации";
        }

        if (containsAny(nameLower, "валют", "currency")) {
            return "Игровая валюта";
        }

        if (containsAny(nameLower, "программ", "software", "софт")) {
            return "Программа";
        }

        return marketType(marketLower);
    }

    /**
     * Тип товара по категории Маркета — запасной вариант,
     * когда в названии типа нет.
     */
    private static String marketType(String marketLower) {

        if (marketLower == null || marketLower.isBlank()) {
            return "Цифровой товар";
        }

        boolean game = isGame(marketLower);

        if (game && containsAny(marketLower, "набор", "pack", "bundle")) {
            return "Игровой набор";
        }

        if (containsAny(marketLower, "валют", "currency")) {
            return "Игровая валюта";
        }

        if (game && containsAny(marketLower, "карт", "card")) {
            return "Подарочная карта";
        }

        if (containsAny(marketLower, "подписк", "subscription")) {
            return "Подписка на сервис";
        }

        if (containsAny(
                marketLower,
                "ключ", "key", "лицензи", "licen", "активац"
        )) {
            return "Ключ активации";
        }

        if (containsAny(marketLower, "программ", "software", "софт")) {
            return "Программа";
        }

        return game ? "Игровой товар" : "Цифровой товар";
    }

    private static boolean isGame(String source) {

        return containsAny(
                source,
                "игров", "игра", "game", "гейм", "валют", "currency",
                "steam", "xbox", "playstation", "nintendo",
                "battle.net", "донат"
        );
    }


    // ==========================================
    // СЕРВИС
    // ==========================================

    /**
     * Название сервиса: бренд из выгрузки, а если его нет —
     * латинские слова в начале названия («Albion Online Набор …»
     * → «Albion Online»). Значение, совпадающее с названием
     * целиком, не используется, чтобы не повторять его дважды.
     */
    private static String serviceName(String name, String brand) {

        String cleanBrand = brand == null ? "" : brand.trim();

        if (!cleanBrand.isEmpty()
                && !cleanBrand.toLowerCase(Locale.ROOT)
                .startsWith("нет бренда")
                && !"no brand".equalsIgnoreCase(cleanBrand)) {
            return cleanBrand;
        }

        List<String> words = new ArrayList<>();

        for (String token : name.split("\\s+")) {

            if (!LATIN_TOKEN.matcher(token).matches()) {
                break;
            }

            words.add(token);

            if (words.size() >= MAX_SERVICE_WORDS) {
                break;
            }
        }

        if (!words.isEmpty()) {
            return String.join(" ", words);
        }

        String shortName = shortName(name);

        if (shortName.isBlank()
                || shortName.equalsIgnoreCase(name.trim())) {
            return null;
        }

        return shortName;
    }


    // ==========================================
    // ФРАЗА ИЗ ОПИСАНИЯ
    // ==========================================

    /**
     * Первая содержательная фраза описания: без служебных
     * обращений продавца, заголовков списков и повторения
     * названия сервиса.
     */
    private static String feature(
            String descriptionHtml,
            String service,
            String name
    ) {

        String plain = HtmlSanitizer.toPlainText(descriptionHtml);

        if (!plain.isBlank()) {

            String serviceLower = service == null
                    ? null
                    : service.toLowerCase(Locale.ROOT);

            String nameLower = name.toLowerCase(Locale.ROOT);

            for (String line : plain.split("\\R")) {

                for (String sentence : SENTENCES.split(line)) {

                    String candidate = normalize(sentence, service);

                    if (!isSuitable(candidate, serviceLower, nameLower)) {
                        continue;
                    }

                    if (candidate.length() >= MIN_SENTENCE_LENGTH) {
                        return candidate;
                    }
                }
            }
        }

        String fallback = restOfName(name, service);

        return fallback.isBlank() ? null : fallback;
    }

    /**
     * Приводит предложение описания к виду, пригодному для карточки:
     * убирает скобки, заголовок вида «iMazing — полный контроль…»
     * и оборот «… — это …».
     */
    private static String normalize(String sentence, String service) {

        String value = PARENTHESES.matcher(sentence).replaceAll(" ");

        value = SPACES.matcher(value).replaceAll(" ").trim();

        value = stripHeadline(value, service);

        int dash = value.indexOf(" — это ");

        if (dash > 0 && dash < 80) {
            value = value.substring(dash + " — это ".length()).trim();
        }

        value = SPACES_BEFORE_PUNCTUATION.matcher(value)
                .replaceAll("$1");

        return value.trim();
    }

    /**
     * Снимает заголовочное «iMazing — » и «iMazing — это »:
     * описание iMazing начинается с рекламного заголовка,
     * и без этого фразой становилось «Боялись потерять фото…»
     * вместо описания самой программы.
     */
    private static String stripHeadline(String value, String service) {

        if (service == null || service.isBlank()) {
            return value;
        }

        String lower = value.toLowerCase(Locale.ROOT);
        String prefix = service.toLowerCase(Locale.ROOT);

        if (!lower.startsWith(prefix)) {
            return value;
        }

        String rest = value.substring(service.length()).trim();

        if (rest.isEmpty() || DASHES.indexOf(rest.charAt(0)) < 0) {
            return value;
        }

        rest = rest.substring(1).trim();

        String restLower = rest.toLowerCase(Locale.ROOT);

        if (restLower.startsWith("это ")) {
            rest = rest.substring(4).trim();
        }

        return rest.isEmpty() ? value : rest;
    }

    private static boolean isSuitable(
            String candidate,
            String serviceLower,
            String nameLower
    ) {

        if (candidate.length() < MIN_SENTENCE_LENGTH) {
            return false;
        }

        String lower = candidate.toLowerCase(Locale.ROOT);

        if (lower.contains("http")
                || lower.contains("?")
                || lower.endsWith(":")) {
            return false;
        }

        // Маркировка списка, эмодзи и кавычки в начале: фраза
        // начинается с первого слова, а не с символа.
        int first = 0;

        while (first < lower.length()
                && !Character.isLetterOrDigit(lower.charAt(first))) {
            first++;
        }

        if (first >= lower.length()
                || !Character.isLetter(lower.charAt(first))) {
            return false;
        }

        String cleaned = lower.substring(first);

        for (String prefix : SKIP_PREFIXES) {

            if (cleaned.startsWith(prefix)) {
                return false;
            }
        }

        for (String prefix : HOOK_PREFIXES) {

            if (cleaned.startsWith(prefix)) {
                return false;
            }
        }

        if (serviceLower != null && cleaned.startsWith(serviceLower)) {
            return false;
        }

        return !cleaned.equals(nameLower);
    }

    // ==========================================
    // ШАБЛОНЫ
    // ==========================================

    private static String shortDescription(
            String type,
            String service,
            String feature,
            String name
    ) {

        String prefix = withService(type, service);

        String body = feature == null
                ? shortName(name)
                : decapitalize(feature);

        return withDot(truncate(
                prefix + " — " + body,
                SHORT_DESCRIPTION_LENGTH
        ));
    }

    /**
     * Строчная первая буква после тире: «… — Ваш личный …» →
     * «… — ваш личный …». Латинские названия («Kling», «iPhone»)
     * и аббревиатуры («ИИ-видеорежиссёр») не трогаем.
     */
    private static String decapitalize(String value) {

        if (value.isEmpty() || !Character.isUpperCase(value.charAt(0))) {
            return value;
        }

        if (Character.UnicodeScript.of(value.charAt(0))
                == Character.UnicodeScript.LATIN) {
            return value;
        }

        if (value.length() > 1 && Character.isUpperCase(value.charAt(1))) {
            return value;
        }

        return Character.toLowerCase(value.charAt(0))
                + value.substring(1);
    }

    /**
     * SEO-заголовок. Тип добавляется, только если его ещё нет
     * в названии: «Купить Пополнение подписки Kling Ai в REMAR»,
     * но без второго «— ключ активации» у iMazing, где тип уже
     * назван в самом названии.
     */
    private static String seoTitle(String name, String type) {

        String shortName = forBuy(shortName(name));

        String title = "Купить " + shortName;

        if (!mentions(shortName, type)) {
            title += " — " + type.toLowerCase(Locale.ROOT);
        }

        return truncate(title + " в REMAR", SEO_TITLE_LENGTH);
    }

    /**
     * Первое слово названия в винительном падеже — после «Купить»:
     * «Купить подписку Kling Ai», а не «Купить Подписка Kling Ai».
     */
    private static String forBuy(String name) {

        if (name.isBlank()) {
            return name;
        }

        int space = name.indexOf(' ');

        String first = space < 0 ? name : name.substring(0, space);

        String rest = space < 0 ? "" : name.substring(space);

        String form = ACCUSATIVE.get(
                first.toLowerCase(Locale.ROOT)
        );

        // «Купить подписку …»: строчная, даже если в названии
        // слово стоит с заглавной буквы.
        return form == null ? name : form + rest;
    }

    /**
     * Назван ли тип товара в названии: сравниваем по началу слов,
     * чтобы «ключ» совпал с «ключом», а «подписка» — с «подписки».
     */
    private static boolean mentions(String text, String type) {

        String lowerText = text.toLowerCase(Locale.ROOT);

        for (String word : type.toLowerCase(Locale.ROOT).split("\\s+")) {

            if (word.length() < 4) {
                continue;
            }

            if (lowerText.contains(word.substring(0, 4))) {
                return true;
            }
        }

        return false;
    }

    /**
     * SEO-описание отличается от краткого: в нём есть цена
     * и ссылка на категорию, а фраза описания урезается
     * под рекомендуемую длину сниппета.
     */
    private static String seoDescription(
            String type,
            String service,
            String feature,
            BigDecimal price,
            boolean fromPrice,
            String categoryName,
            String name
    ) {

        StringBuilder head = new StringBuilder(
                withService(type, service)
        );

        String priceText = formatPrice(price);

        if (priceText != null) {
            head.append(" — ")
                    .append(fromPrice ? "от " : "")
                    .append(priceText)
                    .append(" ₽");
        }

        head.append(". ");

        String longTail = categoryName == null || categoryName.isBlank()
                ? "Купить в каталоге REMAR."
                : "Купить в каталоге «" + categoryName + "».";

        String shortTail = "Купить в REMAR.";

        String body = withDot(
                capitalize(feature == null ? shortName(name) : feature)
        );

        // Если фраза целиком укладывается в сниппет вместе
        // с категорией — используем длинный вариант подписи,
        // иначе оставляем короткий, чтобы не обрезать фразу.
        if (head.length() + body.length() + longTail.length() + 1
                <= SEO_DESCRIPTION_LENGTH) {
            return head + body + " " + longTail;
        }

        int budget = SEO_DESCRIPTION_LENGTH
                - head.length()
                - shortTail.length()
                - 1;

        String text = budget > MIN_SENTENCE_LENGTH
                ? head + truncate(body, budget) + " " + shortTail
                : head + shortTail;

        return truncate(text, SEO_DESCRIPTION_LENGTH);
    }

    private static String withService(String type, String service) {

        return service == null || service.isBlank()
                ? type
                : type + " «" + service + "»";
    }

    private static String restOfName(String name, String service) {

        String shortName = shortName(name);

        if (service == null || !shortName.startsWith(service)) {
            return shortName;
        }

        String rest = shortName.substring(service.length()).trim();

        return rest.isEmpty() ? shortName : rest;
    }

    /**
     * Название без дубля на втором языке: в выгрузке
     * оно хранится как «Albion Online Набор … / Албион Онлайн …».
     */
    private static String shortName(String name) {

        int separator = name.indexOf(" / ");

        String value = separator > 0
                ? name.substring(0, separator)
                : name;

        return SPACES.matcher(value).replaceAll(" ").trim();
    }

    // ==========================================
    // ВСПОМОГАТЕЛЬНОЕ
    // ==========================================

    /**
     * Цена для сниппета: «8 000», «25 840».
     */
    private static String formatPrice(BigDecimal price) {

        if (price == null) {
            return null;
        }

        String plain = price.stripTrailingZeros().toPlainString();

        int dot = plain.indexOf('.');

        String integer = dot < 0 ? plain : plain.substring(0, dot);

        boolean negative = integer.startsWith("-");

        if (negative) {
            integer = integer.substring(1);
        }

        StringBuilder grouped = new StringBuilder();

        int digits = 0;

        for (int index = integer.length() - 1; index >= 0; index--) {

            grouped.append(integer.charAt(index));
            digits++;

            if (digits % 3 == 0 && index > 0) {
                grouped.append(' ');
            }
        }

        String result = grouped.reverse().toString().trim();

        return negative ? "-" + result : result;
    }

    /**
     * Точка в конце фразы: у заголовков описания её нет, а в SEO-
     * описании фраза идёт перед «Купить в каталоге…».
     */
    private static String withDot(String value) {

        if (value.isBlank()) {
            return value;
        }

        char last = value.charAt(value.length() - 1);

        return Character.isLetterOrDigit(last) ? value + "." : value;
    }

    private static String capitalize(String value) {
        if (value.isEmpty()
                || Character.isUpperCase(value.charAt(0))) {
            return value;
        }

        return Character.toUpperCase(value.charAt(0))
                + value.substring(1);
    }

    private static String truncate(String value, int maxLength) {

        if (value == null) {
            return null;
        }

        String text = SPACES.matcher(value).replaceAll(" ").trim();

        if (text.length() <= maxLength) {
            return text;
        }

        int cut = text.lastIndexOf(' ', maxLength - 1);

        if (cut < maxLength / 2) {
            cut = maxLength - 1;
        }

        return text.substring(0, cut).trim() + "…";
    }

    /**
     * Совпадение по ключевым словам: кириллические ищутся
     * подстрокой, латинские — целым словом, чтобы «ai»
     * не срабатывало внутри «chair» или «albion» в тексте.
     */
    private static boolean containsAny(
            String text,
            String... keywords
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
}
