
package com.digitalstore.service;

import com.digitalstore.entity.Order;
import com.digitalstore.entity.ProductVariant;
import com.digitalstore.enums.OrderStatus;

import com.digitalstore.repository.OrderRepository;
import com.digitalstore.repository.ProductVariantRepository;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@SpringBootTest(properties = "crm.enabled=false")
@ActiveProfiles("test")
@Transactional
class CrmOutboxDatabaseTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private ProductVariantRepository variantRepository;

    @Autowired
    private CrmOutboxService outboxService;

    @Test
    void orderIsSuccessfullyProcessedFromDatabase()
            throws Exception {

        List<ProductVariant> variants =
                variantRepository.findAll();

        assertThat(variants)
                .as("В тестовой базе должен быть хотя бы один тариф")
                .isNotEmpty();

        ProductVariant variant = variants.get(0);

        // Создаём отдельный тестовый заказ.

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

        order = orderRepository.saveAndFlush(order);

        // Создаём задание CRM в той же транзакции.

        outboxService.enqueue(order.getId());

        Long orderId = order.getId();

        // Приоритет только нашего тестового задания.
        // PostgreSQL поддерживает значение -infinity.
        // После теста транзакция откатится.

        jdbcTemplate.update("""
                UPDATE crm_outbox
                SET next_attempt_at = '-infinity'::timestamptz
                WHERE order_id = ?
                """, orderId);

        String initialState = jdbcTemplate.queryForObject(
                """
                SELECT state
                FROM crm_outbox
                WHERE order_id = ?
                """,
                String.class,
                orderId
        );

        assertThat(initialState).isEqualTo("PENDING");

        // Имитируем успешный ответ CRM.

        CrmWebhookClient client =
                mock(CrmWebhookClient.class);

        when(client.buildPayload(any(Order.class)))
                .thenReturn(
                        "{\"order_number\":\"TEST\"}"
                                .getBytes(StandardCharsets.UTF_8)
                );

        when(client.send(any(byte[].class)))
                .thenReturn(
                        new CrmWebhookClient.CrmResponse(
                                202,
                                null
                        )
                );

        CrmOutboxProcessor processor =
                new CrmOutboxProcessor(
                        jdbcTemplate,
                        orderRepository,
                        client
                );

        // Метод вызывается внутри тестовой транзакции.

        processor.processNext();

        // Проверяем результат обработки.

        String finalState = jdbcTemplate.queryForObject(
                """
                SELECT state
                FROM crm_outbox
                WHERE order_id = ?
                """,
                String.class,
                orderId
        );

        Integer attempts = jdbcTemplate.queryForObject(
                """
                SELECT attempts
                FROM crm_outbox
                WHERE order_id = ?
                """,
                Integer.class,
                orderId
        );

        Integer httpStatus = jdbcTemplate.queryForObject(
                """
                SELECT last_http_status
                FROM crm_outbox
                WHERE order_id = ?
                """,
                Integer.class,
                orderId
        );

        assertThat(finalState).isEqualTo("SENT");
        assertThat(attempts).isEqualTo(1);
        assertThat(httpStatus).isEqualTo(202);

        verify(client, times(1))
                .buildPayload(argThat(
                        processedOrder ->
                                processedOrder != null
                                        && orderId.equals(
                                        processedOrder.getId()
                                )
                ));

        verify(client, times(1))
                .send(any(byte[].class));
    }
}
