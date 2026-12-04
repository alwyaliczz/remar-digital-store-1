package com.digitalstore.repository;

import com.digitalstore.entity.MarketplaceLink;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Ссылки на магазины продавца вне сайта.
 */
public interface MarketplaceLinkRepository
        extends JpaRepository<MarketplaceLink, Long> {

    List<MarketplaceLink> findByVisibleTrueOrderBySortOrderAscIdAsc();

    List<MarketplaceLink> findAllByOrderBySortOrderAscIdAsc();

    boolean existsByUrlIgnoreCase(String url);

    boolean existsByUrlIgnoreCaseAndIdNot(String url, Long id);

    long countByVisibleTrue();
}
