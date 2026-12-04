package com.digitalstore.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Информационная страница: справка, статья или блоки
 * страницы «О магазине».
 *
 * <p>Содержимое собирается из {@link InfoBlock}: один блок —
 * один абзац, выноска или кнопка. Так администратор меняет
 * текст без правки шаблонов, а страница остаётся предсказуемой
 * по структуре для поисковых систем.</p>
 */
@Entity
@Table(name = "info_pages")
@Getter
@Setter
@NoArgsConstructor
public class InfoPage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private InfoPageSection section;

    @Column(nullable = false, unique = true, length = 120)
    private String slug;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(length = 300)
    private String summary;

    @Column(name = "seo_title", length = 200)
    private String seoTitle;

    @Column(name = "seo_description", length = 300)
    private String seoDescription;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private InfoPageStatus status = InfoPageStatus.DRAFT;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Column(name = "published_at")
    private LocalDateTime publishedAt;

    @OneToMany(
            mappedBy = "page",
            cascade = CascadeType.ALL,
            orphanRemoval = true
    )
    @OrderBy("sortOrder ASC, id ASC")
    private List<InfoBlock> blocks = new ArrayList<>();

    // ==========================================
    // ВЫЧИСЛЯЕМЫЕ ЗНАЧЕНИЯ
    // ==========================================

    /** Опубликована ли страница: только такие видны покупателю. */
    public boolean isPublished() {
        return status == InfoPageStatus.PUBLISHED;
    }

    /**
     * Адрес страницы на витрине. У раздела «О магазине»
     * отдельного slug в адресе нет: страница одна.
     */
    public String getPublicPath() {

        if (section == null || slug == null || slug.isBlank()) {
            return "/";
        }

        if (section.isAbout()) {
            return section.getPathPrefix();
        }

        return section.getPathPrefix() + "/" + slug;
    }

    /** Блоки, которые видит покупатель. */
    public List<InfoBlock> getVisibleBlocks() {

        return blocks.stream()
                .filter(InfoBlock::isVisible)
                .toList();
    }

    /** Есть ли на странице что показать. */
    public boolean isRenderable() {
        return !getVisibleBlocks().isEmpty();
    }

    /** Заголовок для вкладки браузера и сниппета. */
    public String getMetaTitle() {

        if (seoTitle != null && !seoTitle.isBlank()) {
            return seoTitle.trim();
        }

        return title == null ? "" : title.trim();
    }

    /** Описание для meta-тегов и карточек раздела. */
    public String getMetaDescription() {

        if (seoDescription != null && !seoDescription.isBlank()) {
            return seoDescription.trim();
        }

        if (summary != null && !summary.isBlank()) {
            return summary.trim();
        }

        return "";
    }

    /** Дата последнего изменения для карты сайта. */
    public LocalDateTime getLastModified() {

        if (updatedAt != null) {
            return updatedAt;
        }

        return publishedAt;
    }

    public String getSectionLabel() {

        return section == null
                ? ""
                : section.getLabel();
    }

    public String getStatusLabel() {

        return status == null
                ? ""
                : status.getLabel();
    }
}
