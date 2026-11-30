
package com.digitalstore.service;

import com.digitalstore.entity.Order;
import com.digitalstore.entity.ProductVariant;
import com.digitalstore.enums.OrderStatus;
import com.digitalstore.repository.OrderRepository;
import com.digitalstore.repository.ProductVariantRepository;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(properties = "crm.enabled=false")
@ActiveProfiles("test")
class OrderPaymentDatabaseTest {

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private ProductVariantRepository variantRepository;

    @Autowired
    private OrderPaymentService paymentService;

    @MockitoSpyBean
    private CrmOutboxService crmOutboxService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TransactionTemplate transactionTemplate;

    private Long orderId;

    // ==========================================
    // ПОДГОТОВКА ТЕСТОВОГО ЗАКАЗА
    // ==========================================

    @BeforeEach
    void setUp() {

        ProductVariant variant = variantRepository
                .findAll()
                .stream()
                .findFirst()
                .orElseThrow(() ->
                        new IllegalStateException(
                                "В тестовой базе нет тарифов"
                        )
                );

        orderId = transactionTemplate.execute(status -> {

            Order order = new Order();

            order.setOrderNumber(
                    "TEST-" + UUID.randomUUID()
                            .toString()
                            .substring(0, 12)
            );

            order.setEmail("test@example.com");
            order.setProductVariant(variant);
            order.setTotalPrice(variant.getPrice());

            order.setProductName("Тестовый товар");
            order.setVariantName("Тестовый тариф");

            order.setStatus(OrderStatus.PENDING_PAYMENT);
            order.setIdempotencyKey(UUID.randomUUID());

            Order saved = orderRepository.saveAndFlush(order);

            crmOutboxService.enqueue(saved.getId());

            return saved.getId();
        });

        // Имитируем уже отправленный в CRM заказ
        jdbcTemplate.update("""
                UPDATE crm_outbox
                SET state = 'SENT'
                WHERE order_id = ?
                """, orderId);
    }

    // ==========================================
    // УСПЕШНОЕ ПОДТВЕРЖДЕНИЕ
    // ==========================================

    @Test
    void paymentUpdatesOrderAndCrmOutbox() {

        boolean result =
                paymentService.confirmVerifiedPayment(orderId);

        assertThat(result).isTrue();

        assertThat(getPaymentStatus())
                .isEqualTo("COMPLETED");

        assertThat(hasPaidAt())
                .isTrue();

        assertThat(getCrmState())
                .isEqualTo("PENDING");

        assertThat(getRevision())
                .isEqualTo(2L);

        // Повторное подтверждение
        boolean repeated =
                paymentService.confirmVerifiedPayment(orderId);

        assertThat(repeated).isFalse();

        // Версия очереди не должна увеличиться
        assertThat(getRevision())
                .isEqualTo(2L);
    }

    // ==========================================
    // ПРОВЕРКА ОТКАТА ТРАНЗАКЦИИ
    // ==========================================

    @Test
    void crmOutboxFailureRollsBackPayment() {

        // Имитируем ошибку при постановке
        // оплаченного заказа в CRM-очередь.


        transactionTemplate.executeWithoutResult(status -> {

            doThrow(
                    new IllegalStateException(
                            "Simulated CRM outbox failure"
                    )
            ).when(crmOutboxService).enqueue(orderId);

        });


        assertThatThrownBy(() ->
                paymentService.confirmVerifiedPayment(orderId)
        ).isInstanceOf(IllegalStateException.class);

        // Оплата НЕ должна сохраниться
        assertThat(getPaymentStatus())
                .isEqualTo("PENDING_PAYMENT");

        assertThat(hasPaidAt())
                .isFalse();

        // Очередь осталась прежней
        assertThat(getCrmState())
                .isEqualTo("SENT");

        assertThat(getRevision())
                .isEqualTo(1L);
    }

    // ==========================================
    // ПРОВЕРКИ POSTGRESQL
    // ==========================================

    private String getPaymentStatus() {

        return jdbcTemplate.queryForObject("""
                SELECT status
                FROM orders
                WHERE id = ?
                """, String.class, orderId);
    }

    private Boolean hasPaidAt() {

        return jdbcTemplate.queryForObject("""
                SELECT paid_at IS NOT NULL
                FROM orders
                WHERE id = ?
                """, Boolean.class, orderId);
    }

    private String getCrmState() {

        return jdbcTemplate.queryForObject("""
                SELECT state
                FROM crm_outbox
                WHERE order_id = ?
                """, String.class, orderId);
    }

    private Long getRevision() {

        return jdbcTemplate.queryForObject("""
                SELECT revision
                FROM crm_outbox
                WHERE order_id = ?
                """, Long.class, orderId);
    }

    // ==========================================
    // УДАЛЕНИЕ ТЕСТОВЫХ ДАННЫХ
    // ==========================================

    @AfterEach
    void cleanUp() {

        if (orderId == null) {
            return;
        }

        jdbcTemplate.update("""
                DELETE FROM crm_outbox
                WHERE order_id = ?
                """, orderId);

        jdbcTemplate.update("""
                DELETE FROM orders
                WHERE id = ?
                """, orderId);
    }
}
