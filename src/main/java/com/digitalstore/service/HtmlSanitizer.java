
package com.digitalstore.service;

import java.util.Locale;
import java.util.Set;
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

    private static final Set<String> ALLOWED_TAGS = Set.of(
            "p", "br", "strong", "b", "em", "i", "u", "s",
            "ul", "ol", "li", "h2", "h3", "h4",
            "blockquote", "span", "div"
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
     */
    public static String sanitize(String html) {

        if (html == null || html.isBlank()) {
            return null;
        }

        String result = DANGEROUS.matcher(
                html.replace("\r\n", "\n").replace('\r', '\n')
        ).replaceAll(" ");
        result = COMMENT.matcher(result).replaceAll(" ");

        result = TAG.matcher(result).replaceAll(match -> {

            String name = match.group(1).toLowerCase(Locale.ROOT);

            if (!ALLOWED_TAGS.contains(name)) {
                return " ";
            }

            if ("br".equals(name)) {
                return "<br>";
            }

            boolean closing = match.group().trim().startsWith("</");

            return closing ? "</" + name + ">" : "<" + name + ">";
        });

        result = TEXT_NEWLINES.matcher(result).replaceAll(match ->
                match.group().length() > 1 ? "<br><br>" : "<br>"
        );

        result = result
                .replace("&nbsp;", " ")
                .replace('\u00a0', ' ')
                .replaceAll("(\\s*<br>\\s*){3,}", "<br><br>")
                .trim();

        if (result.length() > MAX_HTML_LENGTH) {
            result = result.substring(0, MAX_HTML_LENGTH);
        }

        return result.isBlank() ? null : result;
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
