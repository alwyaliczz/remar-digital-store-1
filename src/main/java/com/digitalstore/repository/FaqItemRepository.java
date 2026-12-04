package com.digitalstore.repository;

import com.digitalstore.entity.FaqItem;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Вопросы и ответы магазина.
 */
public interface FaqItemRepository
        extends JpaRepository<FaqItem, Long> {

    List<FaqItem> findByPublishedTrueOrderBySortOrderAscIdAsc();

    List<FaqItem> findAllByOrderBySortOrderAscIdAsc();

    boolean existsByQuestionIgnoreCase(String question);

    long countByPublishedTrue();
}
