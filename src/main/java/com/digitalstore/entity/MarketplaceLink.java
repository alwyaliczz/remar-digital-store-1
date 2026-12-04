package com.digitalstore.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Магазин, где продавец представлен помимо сайта.
 *
 * <p>Ссылки показываются на странице «О магазине» и попадают
 * в разметку {@code OnlineStore.sameAs}. Это подтверждение
 * для поиска и ИИ-сервисов, что аккаунты на маркетплейсах
 * принадлежат тому же продавцу.</p>
 */
@Entity
@Table(name = "marketplace_links")
@Getter
@Setter
@NoArgsConstructor
public class MarketplaceLink {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false, unique = true, length = 300)
    private String url;

    @Column(length = 200)
    private String note;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(nullable = false)
    private boolean visible = true;

    /** Домен для подписи в карточке: ozon.ru, market.yandex.ru. */
    public String getDomain() {

        if (url == null || url.isBlank()) {
            return "";
        }

        String value = url.trim()
                .replaceFirst("(?i)^https?://", "");

        int slash = value.indexOf('/');

        return slash < 0
                ? value
                : value.substring(0, slash);
    }

    public String getStatusLabel() {

        return visible
                ? "Показывается"
                : "Скрыт";
    }
}
