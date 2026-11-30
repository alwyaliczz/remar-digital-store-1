
package com.digitalstore.repository;

import com.digitalstore.entity.Order;
import com.digitalstore.enums.OrderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface OrderRepository extends JpaRepository<Order, Long> {

    // ==========================================
    // ОСНОВНЫЕ ОПЕРАЦИИ
    // ==========================================

    Optional<Order> findByOrderNumber(String orderNumber);

    boolean existsByOrderNumber(String orderNumber);

    // ==========================================
    // ЗАЩИТА ОТ ДУБЛИРОВАНИЯ ЗАКАЗОВ
    // ==========================================

    Optional<Order> findByIdempotencyKey(UUID idempotencyKey);

    // ==========================================
    // АДМИНИСТРАТИВНАЯ ПАНЕЛЬ
    // ==========================================

    // Все заказы
    @EntityGraph(attributePaths = {
            "productVariant",
            "productVariant.product"
    })
    Page<Order> findAllByOrderByCreatedAtDescIdDesc(
            Pageable pageable
    );

    // Поиск по номеру заказа
    @EntityGraph(attributePaths = {
            "productVariant",
            "productVariant.product"
    })
    Page<Order> findByOrderNumberContainingIgnoreCaseOrderByCreatedAtDescIdDesc(
            String orderNumber,
            Pageable pageable
    );

    // Поиск по email
    @EntityGraph(attributePaths = {
            "productVariant",
            "productVariant.product"
    })
    Page<Order> findByEmailContainingIgnoreCaseOrderByCreatedAtDescIdDesc(
            String email,
            Pageable pageable
    );

    // Фильтрация по статусу
    @EntityGraph(attributePaths = {
            "productVariant",
            "productVariant.product"
    })
    Page<Order> findByStatusOrderByCreatedAtDescIdDesc(
            OrderStatus status,
            Pageable pageable
    );

    // ==========================================
    // ПОДРОБНАЯ ИНФОРМАЦИЯ О ЗАКАЗЕ
    // ==========================================

    @EntityGraph(attributePaths = {
            "productVariant",
            "productVariant.product"
    })
    @Query("""
            SELECT o
            FROM Order o
            WHERE o.id = :id
            """)
    Optional<Order> findByIdWithDetails(
            @Param("id") Long id
    );

    // ==========================================
    // ПУБЛИЧНАЯ ПРОВЕРКА ЗАКАЗА
    // ==========================================

    @Query("""
            SELECT o
            FROM Order o
            JOIN FETCH o.productVariant v
            JOIN FETCH v.product
            WHERE o.orderNumber = :orderNumber
              AND LOWER(o.email) = :email
            """)
    Optional<Order> findForCustomerCheck(
            @Param("orderNumber") String orderNumber,
            @Param("email") String email
    );


    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT o
        FROM Order o
        WHERE o.id = :id
        """)
    Optional<Order> findByIdForPaymentUpdate(
            @Param("id") Long id
    );

}
