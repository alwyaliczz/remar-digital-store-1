
package com.digitalstore.repository;

import com.digitalstore.entity.Category;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface CategoryRepository
        extends JpaRepository<Category, Long> {

    // Категории в алфавитном порядке для выпадающих списков
    List<Category> findAllByOrderByNameAsc();

    Optional<Category> findBySlug(String slug);

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);

    boolean existsBySlug(String slug);

    // Количество товаров по категориям одним запросом.
    // Нужно для списка категорий в админке.
    @Query("""
        SELECT p.category.id AS categoryId, COUNT(p) AS productCount
        FROM Product p
        GROUP BY p.category.id
        """)
    List<CategoryProductCount> countProductsByCategory();

    interface CategoryProductCount {

        Long getCategoryId();

        Long getProductCount();
    }
}
