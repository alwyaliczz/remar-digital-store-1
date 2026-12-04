package com.digitalstore.repository;

import com.digitalstore.entity.InfoPage;
import com.digitalstore.entity.InfoPageSection;
import com.digitalstore.entity.InfoPageStatus;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * Информационные страницы.
 *
 * <p>Блоки подгружаются вместе со страницей: шаблоны получают
 * уже собранный список, поэтому ленивая загрузка не рвётся
 * при выключенном {@code open-in-view}.</p>
 */
public interface InfoPageRepository
        extends JpaRepository<InfoPage, Long> {

    @EntityGraph(attributePaths = "blocks")
    Optional<InfoPage> findBySlug(String slug);

    @EntityGraph(attributePaths = "blocks")
    Optional<InfoPage> findBySectionAndSlug(
            InfoPageSection section,
            String slug
    );

    @EntityGraph(attributePaths = "blocks")
    List<InfoPage> findBySectionAndStatusOrderBySortOrderAscIdAsc(
            InfoPageSection section,
            InfoPageStatus status
    );

    @EntityGraph(attributePaths = "blocks")
    List<InfoPage> findAllByOrderBySortOrderAscIdAsc();

    /**
     * Страница с блоками по идентификатору.
     *
     * <p>Шаблоны админки читают {@code page.visibleBlocks} уже
     * после закрытия транзакции сервиса, поэтому блоки забираем
     * тем же запросом: иначе при выключенном
     * {@code open-in-view} вылетает {@code LazyInitializationException}.</p>
     */
    @EntityGraph(attributePaths = "blocks")
    Optional<InfoPage> findWithBlocksById(Long id);

    boolean existsBySlug(String slug);

    boolean existsBySlugAndIdNot(String slug, Long id);

    long countBySection(InfoPageSection section);
}
