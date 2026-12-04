package com.digitalstore.entity;

import com.digitalstore.service.HtmlSanitizer;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Вопрос и ответ магазина.
 *
 * <p>Одна запись используется в трёх местах: на странице
 * {@code /faq}, в разметке {@code FAQPage} и в файле
 * {@code llms.txt}. Поэтому ответ хранится в двух видах —
 * HTML для страницы и обычный текст для разметки: поисковые
 * системы требуют, чтобы разметка совпадала с видимым текстом.</p>
 */
@Entity
@Table(name = "faq_items")
@Getter
@Setter
@NoArgsConstructor
public class FaqItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "group_code", nullable = false, length = 30)
    private FaqGroup group = FaqGroup.OTHER;

    @Column(nullable = false, length = 300)
    private String question;

    @Column(name = "answer_html", nullable = false, columnDefinition = "TEXT")
    private String answerHtml;

    @Column(nullable = false)
    private boolean published = true;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    // ==========================================
    // ВЫЧИСЛЯЕМЫЕ ЗНАЧЕНИЯ
    // ==========================================

    /** Ответ без разметки: для JSON-LD и llms.txt. */
    public String getAnswerText() {

        return HtmlSanitizer.toPlainText(answerHtml)
                .replace("\n", " ")
                .trim();
    }

    /** Якорь вопроса: ссылка на конкретный ответ. */
    public String getAnchor() {
        return "faq-" + (id == null ? "new" : id);
    }

    public String getGroupLabel() {

        return group == null
                ? ""
                : group.getLabel();
    }

    public String getStatusLabel() {

        return published
                ? "Опубликован"
                : "Черновик";
    }
}
