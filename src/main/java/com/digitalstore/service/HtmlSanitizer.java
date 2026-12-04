
package com.digitalstore.service;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Приведение HTML-описаний товаров к безопасному виду.
 *
 * <p>Используется при сохранении товара из конструктора
 * и при импорте карточек из Яндекс.Маркета: описание
 * хранится как HTML и выводится на странице товара
 * без экранирования, поэтому из разметки удаляется всё,
 * кроме простого форматирования.</p>
 */
public final class HtmlSanitizer {

    private static final int MAX_HTML_LENGTH = 30000;

    /**
     * Предел длины текста информационной страницы. В отличие
     * от описания товара превышение не обрезается молча:
     * администратор получает ошибку и решает, что сократить.
     */
    private static final int MAX_CONTENT_LENGTH = 60000;

    private static final Set<String> ALLOWED_TAGS = Set.of(
            "p", "br", "strong", "b", "em", "i", "u", "s",
            "ul", "ol", "li", "h2", "h3", "h4",
            "blockquote", "span", "div"
    );

    /**
     * Контент информационных страниц дополнительно разрешает
     * ссылки: без них справка не может отправить покупателя
     * к проверке оплаты или в каталог.
     */
    private static final Set<String> CONTENT_ALLOWED_TAGS = Set.of(
            "p", "br", "strong", "b", "em", "i", "u", "s",
            "ul", "ol", "li", "h2", "h3", "h4",
            "blockquote", "span", "div", "a"
    );

    private static final Pattern HREF_ATTRIBUTE = Pattern.compile(
            "(?is)\\bhref\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))"
    );

    private static final Pattern DANGEROUS = Pattern.compile(
            "(?is)<\\s*(script|style|iframe|object|embed|noscript"
                    + "|template|svg|math)[^>]*>.*?</\\s*\\1\\s*>"
    );

    private static final Pattern COMMENT = Pattern.compile(
            "(?s)<!--.*?-->"
    );

    private static final Pattern TAG = Pattern.compile(
            "(?i)<\\s*/?\\s*([a-z][a-z0-9]*)\\b[^>]*>"
    );

    private static final Pattern BLOCK_END = Pattern.compile(
            "(?i)</(p|div|li|h[1-6]|blockquote|tr)>"
    );

    private static final Pattern BR = Pattern.compile(
            "(?i)<br\\s*/?>"
    );

    private static final Pattern SPACES = Pattern.compile(
            "[\\t\\x0B\\f\\r ]+"
    );

    /**
     * Переводы строк в обычном тексте. В разметке
     * они не трогаются: перенос между тегами
     * не должен превращаться в лишний {@code <br>}.
     */
    private static final Pattern TEXT_NEWLINES = Pattern.compile(
            "(?<=[^<>])\\n+(?=[^<>])"
    );

    private static final Pattern NUMERIC_ENTITY = Pattern.compile(
            "&#(x?)([0-9a-fA-F]+);"
    );

    private HtmlSanitizer() {
    }

    /**
     * Оставляет только разрешённые теги без атрибутов.
     *
     * <p>Используется для описания товара: ссылки в нём
     * не нужны, поэтому тег {@code <a>} удаляется вместе
     * с адресом.</p>
     */
    public static String sanitize(String html) {

        if (html == null || html.isBlank()) {
            return null;
        }

        String result = clean(html, ALLOWED_TAGS, false);

        if (result.length() > MAX_HTML_LENGTH) {
            result = result.substring(0, MAX_HTML_LENGTH);
        }

        return result.isBlank() ? null : result;
    }

    /**
     * Очищает текст информационной страницы: разрешает ссылки
     * на http(s)-адреса и внутренние пути, но не даёт вывести
     * опасный адрес в {@code href}.
     *
     * <p>Превышение длины — ошибка, а не молчаливая обрезка:
     * текст страницы пишет человек, и он должен знать, что
     * часть текста не сохранится.</p>
     *
     * @throws IllegalArgumentException если текст длиннее
     *         {@value #MAX_CONTENT_LENGTH} символов
     */
    public static String sanitizeContent(String html) {

        if (html == null || html.isBlank()) {
            return null;
        }

        if (html.length() > MAX_CONTENT_LENGTH) {

            throw new IllegalArgumentException(
                    "Текст блока не должен превышать "
                            + MAX_CONTENT_LENGTH
                            + " символов"
            );
        }

        String result = clean(html, CONTENT_ALLOWED_TAGS, true);

        return result.isBlank() ? null : result;
    }

    /**
     * Проверяет адрес ссылки: только http(s), внутренний путь
     * или якорь. Протокол-относительные адреса ({@code //host})
     * и {@code javascript:} отклоняются.
     */
    public static boolean isSafeLinkUrl(String url) {

        if (url == null) {
            return false;
        }

        String value = url.trim();

        if (value.isEmpty() || value.length() > 300) {
            return false;
        }

        for (int index = 0; index < value.length(); index++) {

            char symbol = value.charAt(index);

            if (Character.isWhitespace(symbol)
                    || Character.isISOControl(symbol)
                    || symbol == '"'
                    || symbol == '<'
                    || symbol == '>') {

                return false;
            }
        }

        String lowerCase = value.toLowerCase(Locale.ROOT);

        if (lowerCase.startsWith("http://")
                || lowerCase.startsWith("https://")) {

            return lowerCase.length() > "https://".length();
        }

        if (value.startsWith("//")) {
            return false;
        }

        if (value.startsWith("#")) {
            return value.length() > 1;
        }

        return value.startsWith("/");
    }

    /**
     * Адрес ссылки в нормальном виде: обрезает пробелы
     * и отклоняет недопустимые значения.
     */
    public static String normalizeLinkUrl(String url) {

        if (url == null || url.isBlank()) {
            return null;
        }

        String value = url.trim();

        if (!isSafeLinkUrl(value)) {

            throw new IllegalArgumentException(
                    "Ссылка должна начинаться с https://, "
                            + "http://, / или #"
            );
        }

        return value;
    }

    /**
     * Текст без разметки, по одному абзацу в строке.
     */
    public static String toPlainText(String html) {

        if (html == null || html.isBlank()) {
            return "";
        }

        String text = DANGEROUS.matcher(html).replaceAll(" ");
        text = COMMENT.matcher(text).replaceAll(" ");
        text = BR.matcher(text).replaceAll("\n");
        text = BLOCK_END.matcher(text).replaceAll("\n");
        text = TAG.matcher(text).replaceAll(" ");

        return joinLines(unescape(text));
    }

    // ==========================================
    // ОБЩАЯ ОЧИСТКА РАЗМЕТКИ
    // ==========================================

    private static String clean(
            String html,
            Set<String> allowedTags,
            boolean allowLinks
    ) {

        String result = DANGEROUS.matcher(
                html.replace("\r\n", "\n").replace('\r', '\n')
        ).replaceAll(" ");
        result = COMMENT.matcher(result).replaceAll(" ");

        result = TAG.matcher(result).replaceAll(match -> {

            String name = match.group(1).toLowerCase(Locale.ROOT);

            if (!allowedTags.contains(name)) {
                return " ";
            }

            if ("br".equals(name)) {
                return "<br>";
            }

            boolean closing = match.group().trim().startsWith("</");

            if (closing) {
                return "</" + name + ">";
            }

            if (allowLinks && "a".equals(name)) {

                String href = safeHref(match.group());

                return href == null
                        ? "<a>"
                        : "<a href=\"" + href + "\" rel=\"noopener\">";
            }

            return "<" + name + ">";
        });

        result = TEXT_NEWLINES.matcher(result).replaceAll(match ->
                match.group().length() > 1 ? "<br><br>" : "<br>"
        );

        return result
                .replace("&nbsp;", " ")
                .replace('\u00a0', ' ')
                .replaceAll("(\\s*<br>\\s*){3,}", "<br><br>")
                .trim();
    }

    /**
     * Достаёт ссылку из открывающего тега и оставляет её,
     * только если адрес безопасен. Остальные атрибуты
     * отбрасываются: классы и обработчики в контенте не нужны.
     */
    private static String safeHref(String tag) {

        Matcher matcher = HREF_ATTRIBUTE.matcher(tag);

        if (!matcher.find()) {
            return null;
        }

        String raw = matcher.group(1) != null
                ? matcher.group(1)
                : matcher.group(2) != null
                        ? matcher.group(2)
                        : matcher.group(3);

        if (raw == null) {
            return null;
        }

        String href = unescape(raw).trim();

        if (!isSafeLinkUrl(href)) {
            return null;
        }

        return escapeAttribute(href);
    }

    private static String escapeAttribute(String value) {

        return value
                .replace("&", "&amp;")
                .replace("\"", "&quot;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }


    // ==========================================
    // ВСПОМОГАТЕЛЬНОЕ
    // ==========================================

    private static String joinLines(String text) {

        StringBuilder result = new StringBuilder(text.length());

        for (String line : text.split("\\R")) {

            String cleaned = SPACES.matcher(line).replaceAll(" ").trim();

            if (cleaned.isEmpty()) {
                continue;
            }

            if (result.length() > 0) {
                result.append('\n');
            }

            result.append(cleaned);
        }

        return result.toString();
    }

    private static String unescape(String text) {

        String result = NUMERIC_ENTITY.matcher(text).replaceAll(match -> {

            String digits = match.group(2);
            int radix = "x".equalsIgnoreCase(match.group(1)) ? 16 : 10;

            try {
                int codePoint = Integer.parseInt(digits, radix);
                return new String(Character.toChars(codePoint));
            } catch (IllegalArgumentException exception) {
                return " ";
            }
        });

        return result
                .replace("&nbsp;", " ")
                .replace("&laquo;", "«")
                .replace("&raquo;", "»")
                .replace("&mdash;", "—")
                .replace("&ndash;", "–")
                .replace("&hellip;", "…")
                .replace("&quot;", "\"")
                .replace("&apos;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&amp;", "&");
    }

    /**
     * Схлопывает пробелы, в том числе неразрывные,
     * в разобранных значениях (цена, ссылки).
     */
    public static String collapseSpaces(String value) {

        if (value == null) {
            return "";
        }

        return SPACES.matcher(
                value.replace('\u00a0', ' ')
        ).replaceAll(" ").trim();
    }
}
