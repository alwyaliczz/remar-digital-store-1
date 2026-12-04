
package com.digitalstore.dto;

/**
 * Метаданные публичной страницы: заголовок, описание, canonical,
 * картинка для соцсетей и правила индексации.
 *
 * <p>Шаблоны не собирают meta-теги сами — они получают готовый
 * объект из контроллера, поэтому разметку можно проверить
 * обычными unit-тестами.</p>
 */
public record PageMeta(
        String title,
        String description,
        String canonicalUrl,
        String imageUrl,
        String ogType,
        String robots
) {

    /** Страница индексируется и её ссылки обходятся. */
    public static final String INDEX_FOLLOW = "index, follow";

    /** Страница не индексируется, но ссылки обходятся. */
    public static final String NOINDEX_FOLLOW = "noindex, follow";

    /** Служебная страница: не индексируется и не обходится. */
    public static final String NOINDEX_NOFOLLOW = "noindex, nofollow";

    /** Есть ли абсолютный адрес картинки для Open Graph. */
    public boolean hasImage() {

        return imageUrl != null && !imageUrl.isBlank();
    }
}
