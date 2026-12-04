package com.digitalstore.entity;

/**
 * Раздел информационного контента.
 *
 * <p>Раздел определяет адрес страницы и то, куда она попадает
 * в навигации: «Помощь» и «Статьи» имеют собственные хабы
 * ({@code /help} и {@code /articles}), «О магазине» — одна
 * страница {@code /about}, блоки которой дополняют статический
 * шаблон, а «Документы» — юридические тексты
 * ({@code /legal/privacy}, {@code /legal/terms}). У документов
 * нет списка материалов: ссылки на них стоят только в подвале
 * сайта.</p>
 */
public enum InfoPageSection {

    HELP("Помощь", "/help"),

    ARTICLE("Статьи", "/articles"),

    ABOUT("О магазине", "/about"),

    LEGAL("Документы", "/legal");

    private final String label;
    private final String pathPrefix;

    InfoPageSection(String label, String pathPrefix) {
        this.label = label;
        this.pathPrefix = pathPrefix;
    }

    public String getLabel() {
        return label;
    }

    public String getPathPrefix() {
        return pathPrefix;
    }

    /** У раздела есть страница-список опубликованных материалов. */
    public boolean isHubAvailable() {
        return this == HELP || this == ARTICLE;
    }

    /**
     * Страницу раздела нельзя удалить: её адрес занят
     * контроллером («О магазине») или закреплён за обязательным
     * документом магазина («Документы»).
     */
    public boolean isProtected() {
        return this == ABOUT || this == LEGAL;
    }

    public boolean isAbout() {
        return this == ABOUT;
    }

    public boolean isHelp() {
        return this == HELP;
    }

    public boolean isArticle() {
        return this == ARTICLE;
    }

    public boolean isLegal() {
        return this == LEGAL;
    }
}
