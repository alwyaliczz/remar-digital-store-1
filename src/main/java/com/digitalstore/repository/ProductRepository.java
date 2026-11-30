
package com.digitalstore.repository;

import com.digitalstore.entity.Product;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ProductRepository
        extends JpaRepository<Product, Long> {

    // ==========================================
    // ОПУБЛИКОВАННЫЕ ТОВАРЫ
    // ==========================================

    List<Product> findByPublishedTrue();

    List<Product> findByCategoryIdAndPublishedTrue(
            Long categoryId
    );
    long countByCategoryId(Long categoryId);

    @EntityGraph(attributePaths = {"category"})
    Optional<Product> findBySlugAndPublishedTrue(String slug);

    // ==========================================
    // ПОИСК ПО ВСЕМУ КАТАЛОГУ
    // ==========================================

    @Query("""
            SELECT p
            FROM Product p
            WHERE p.published = true
              AND (
                  LOWER(p.name) LIKE :pattern ESCAPE '!'
                  OR LOWER(COALESCE(p.description, ''))
                     LIKE :pattern ESCAPE '!'
              )
            ORDER BY p.id DESC
            """)
    List<Product> searchPublishedProducts(
            @Param("pattern") String pattern
    );

    // ==========================================
    // ПОИСК ВНУТРИ КАТЕГОРИИ
    // ==========================================

    @Query("""
            SELECT p
            FROM Product p
            WHERE p.published = true
              AND p.category.id = :categoryId
              AND (
                  LOWER(p.name) LIKE :pattern ESCAPE '!'
                  OR LOWER(COALESCE(p.description, ''))
                     LIKE :pattern ESCAPE '!'
              )
            ORDER BY p.id DESC
            """)
    List<Product> searchPublishedProductsByCategory(
            @Param("categoryId") Long categoryId,
            @Param("pattern") String pattern
    );

    // ==========================================
    // СОВМЕСТИМОСТЬ С ДРУГИМИ МОДУЛЯМИ
    // ==========================================

    List<Product> findByActiveTrue();

    List<Product> findByCategoryIdAndActiveTrue(
            Long categoryId
    );

    Optional<Product> findBySlug(String slug);

    boolean existsBySlug(String slug);
}
