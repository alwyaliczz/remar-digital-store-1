
package com.digitalstore.repository;

import com.digitalstore.entity.ProductVariant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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
