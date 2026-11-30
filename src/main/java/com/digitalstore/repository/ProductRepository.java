
package com.digitalstore.repository;

import com.digitalstore.entity.Product;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ProductRepository
        extends JpaRepository<Product, Long> {

    // ==========================================
    // СПИСОК ТОВАРОВ ДЛЯ АДМИНИСТРАТОРА
    // ==========================================

    // Категория подгружается сразу, чтобы список
    // отдавался одним запросом без N+1.

    @EntityGraph(attributePaths = {"category"})
    List<Product> findAllByOrderByIdDesc();

    @EntityGraph(attributePaths = {"category"})
    List<Product> findByCategoryIdOrderByIdDesc(Long categoryId);

    @EntityGraph(attributePaths = {"category"})
    @Query("""
            SELECT p
            FROM Product p
            WHERE LOWER(p.name) LIKE :pattern ESCAPE '!'
               OR LOWER(p.slug) LIKE :pattern ESCAPE '!'
            ORDER BY p.id DESC
            """)
    List<Product> searchAdminProducts(
            @Param("pattern") String pattern
    );

    @EntityGraph(attributePaths = {"category"})
    @Query("""
            SELECT p
            FROM Product p
            WHERE p.category.id = :categoryId
              AND (
                  LOWER(p.name) LIKE :pattern ESCAPE '!'
                  OR LOWER(p.slug) LIKE :pattern ESCAPE '!'
              )
            ORDER BY p.id DESC
            """)
    List<Product> searchAdminProductsByCategory(
            @Param("categoryId") Long categoryId,
            @Param("pattern") String pattern
    );

    // ==========================================
    // ОПУБЛИКОВАННЫЕ ТОВАРЫ
    // ==========================================

    @EntityGraph(attributePaths = {"category"})
    List<Product> findByPublishedTrue();

    @EntityGraph(attributePaths = {"category"})
    List<Product> findByCategoryIdAndPublishedTrue(
            Long categoryId
    );

    @EntityGraph(attributePaths = {"category"})
    Optional<Product> findBySlugAndPublishedTrue(String slug);

    /**
     * Опубликованные активные товары из ручной подборки «Хит продаж».
     *
     * <p>Товар попадает в подборку, только если у него есть хотя бы
     * один активный тариф с ценой. Это защищает витрину от карточек
     * без цены, даже если администратор отметил их как хит.</p>
     */
    @EntityGraph(attributePaths = {"category"})
    @Query("""
            SELECT p
            FROM Product p
            WHERE p.published = true
              AND p.active = true
              AND p.bestseller = true
              AND EXISTS (
                  SELECT v.id
                  FROM ProductVariant v
                  WHERE v.product = p
                    AND v.active = true
                    AND v.price IS NOT NULL
              )
            ORDER BY p.bestsellerOrder ASC, p.id ASC
            """)
    List<Product> findBestsellerProducts();

    // ==========================================
    // ПОИСК ПО ВСЕМУ КАТАЛОГУ
    // ==========================================

    @EntityGraph(attributePaths = {"category"})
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

    @EntityGraph(attributePaths = {"category"})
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

    @EntityGraph(attributePaths = {"category"})
    Optional<Product> findById(Long id);

    /**
     * Блокировка товара на время первичной генерации отзывов.
     * Защищает от дублей при одновременном запуске нескольких
     * экземпляров приложения.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM Product p WHERE p.id = :id")
    Optional<Product> findByIdForUpdate(@Param("id") Long id);

    /**
     * Товары, для которых первичная генерация ещё не выполнялась.
     */
    List<Product> findByReviewsSeededAtIsNullOrderByIdAsc();

    // ==========================================
    // СОВМЕСТИМОСТЬ С ДРУГИМИ МОДУЛЯМИ
    // ==========================================

    List<Product> findByActiveTrue();

    List<Product> findByCategoryIdAndActiveTrue(
            Long categoryId
    );

    Optional<Product> findBySlug(String slug);

    boolean existsBySlug(String slug);

    /**
     * Идентификаторы и названия всех товаров — для проверки
     * дублей и поиска существующей карточки при импорте.
     */
    @Query("SELECT p.id AS id, p.name AS name FROM Product p")
    List<ProductNameView> findAllNames();

    /**
     * Проекция названия товара.
     */
    interface ProductNameView {

        Long getId();

        String getName();
    }
}
