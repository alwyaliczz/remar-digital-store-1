package com.digitalstore.entity;

/**
 * Вид блока информационной страницы.
 *
 * <p>Набор намеренно небольшой: администратор заполняет
 * редактор, а не собирает вёрстку. Текст хранится в
 * безопасном виде — HTML прогоняется через
 * {@code HtmlSanitizer.sanitizeContent}, ссылки разрешены
 * только на http(s)-адреса и внутренние пути.</p>
 */
public enum InfoBlockType {

    /** Обычный текст без разметки. */
    TEXT("Текст"),

    /** HTML с абзацами, списками и безопасными ссылками. */
    HTML("Текст с разметкой"),

    /** Выделенная выноска: важное условие или предупреждение. */
    CALLOUT("Выноска"),

    /** Короткий призыв с кнопкой-ссылкой. */
    CTA("Кнопка-ссылка");

    private final String label;

    InfoBlockType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** Текст блока выводится как HTML, а не экранируется. */
    public boolean isRichText() {
        return this != TEXT;
    }

    /** Блоку нужна ссылка: иначе кнопка не отрисуется. */
    public boolean isLink() {
        return this == CTA;
    }
}
