package com.digitalstore.repository;

import com.digitalstore.entity.InfoBlock;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * Блоки информационных страниц.
 */
public interface InfoBlockRepository
        extends JpaRepository<InfoBlock, Long> {

    List<InfoBlock> findByPageIdOrderBySortOrderAscIdAsc(Long pageId);

    Optional<InfoBlock> findByIdAndPageId(Long id, Long pageId);

    long countByPageIdAndVisibleTrue(Long pageId);

    /** Следующий порядковый номер для нового блока. */
    @Query("""
            select coalesce(max(b.sortOrder), 0)
            from InfoBlock b
            where b.page.id = :pageId
            """)
    int findMaxSortOrder(@Param("pageId") Long pageId);

    /**
     * Все блоки со ссылками: нужны, чтобы не удалить страницу,
     * на которую ссылаются другие материалы.
     */
    @Query("""
            select b
            from InfoBlock b
            where b.linkUrl is not null
            """)
    List<InfoBlock> findAllWithLink();
}
