
package com.digitalstore.repository;

import com.digitalstore.entity.ProductVariant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProductVariantRepository
        extends JpaRepository<ProductVariant, Long> {

    // Активные тарифы для покупателей
    List<ProductVariant> findByProductIdAndActiveTrue(
            Long productId
    );

    // Все тарифы для административной панели
    List<ProductVariant> findByProductIdOrderByIdAsc(
            Long productId
    );

    // Статистика тарифов для списка товаров в админке.
    // Один агрегирующий запрос вместо запросов по каждому товару.
    @Query("""
        SELECT v.product.id AS productId,
               COUNT(v) AS totalCount,
               SUM(CASE WHEN v.active = true THEN 1 ELSE 0 END) AS activeCount,
               MIN(CASE WHEN v.active = true THEN v.price ELSE NULL END) AS minActivePrice
        FROM ProductVariant v
        WHERE v.product.id IN :productIds
        GROUP BY v.product.id
        """)
    List<VariantStats> findStatsByProductIds(
            @Param("productIds") Collection<Long> productIds
    );

    // Проекция результата агрегирующего запроса
    interface VariantStats {

        Long getProductId();

        Long getTotalCount();

        Long getActiveCount();

        BigDecimal getMinActivePrice();
    }

    // Тариф вместе с товаром для оформления заказа
    @Query("""
        SELECT v
        FROM ProductVariant v
        JOIN FETCH v.product
        WHERE v.id = :id
        """)
    Optional<ProductVariant> findByIdWithProduct(
            @Param("id") Long id
    );
}
