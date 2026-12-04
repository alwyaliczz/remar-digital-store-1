package com.digitalstore.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Блок информационной страницы.
 *
 * <p>Текст хранится уже очищенным: {@code HtmlSanitizer}
 * оставляет только простое форматирование и безопасные
 * ссылки, поэтому шаблон выводит его без экранирования.
 * Для типа {@link InfoBlockType#TEXT} разметки нет — такой
 * текст выводится как обычная строка.</p>
 */
@Entity
@Table(name = "info_blocks")
@Getter
@Setter
@NoArgsConstructor
public class InfoBlock {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "page_id", nullable = false)
    private InfoPage page;

    @Enumerated(EnumType.STRING)
    @Column(name = "block_type", nullable = false, length = 20)
    private InfoBlockType blockType = InfoBlockType.TEXT;

    @Column(length = 200)
    private String heading;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String body;

    @Column(name = "link_label", length = 120)
    private String linkLabel;

    @Column(name = "link_url", length = 255)
    private String linkUrl;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(nullable = false)
    private boolean visible = true;

    // ==========================================
    // ВЫЧИСЛЯЕМЫЕ ЗНАЧЕНИЯ
    // ==========================================

    /** Якорь блока: ссылка из оглавления страницы. */
    public String getAnchor() {
        return "block-" + (id == null ? "new" : id);
    }

    public boolean isRichText() {

        return blockType != null
                && blockType.isRichText();
    }

    public boolean isText() {

        return blockType == null
                || blockType == InfoBlockType.TEXT;
    }

    public boolean isCallout() {
        return blockType == InfoBlockType.CALLOUT;
    }

    public boolean isCta() {
        return blockType == InfoBlockType.CTA;
    }

    /** У блока есть кнопка: заполнены подпись и адрес. */
    public boolean isLinkReady() {

        return linkLabel != null && !linkLabel.isBlank()
                && linkUrl != null && !linkUrl.isBlank();
    }

    public String getTypeLabel() {

        return blockType == null
                ? ""
                : blockType.getLabel();
    }
}
