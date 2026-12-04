package com.digitalstore.dto;

/**
 * Уровень хлебных крошек для разметки {@code BreadcrumbList}.
 *
 * <p>Один и тот же элемент используется на страницах товаров,
 * справки и статей, поэтому имена и адреса собираются
 * в контроллерах, а не в шаблонах.</p>
 */
public record Breadcrumb(String name, String url) {
}
