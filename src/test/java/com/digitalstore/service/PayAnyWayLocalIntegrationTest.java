
package com.digitalstore.service;

import com.digitalstore.entity.Order;
import com.digitalstore.entity.ProductVariant;
import com.digitalstore.enums.OrderStatus;
import com.digitalstore.repository.OrderRepository;
import com.digitalstore.repository.ProductVariantRepository;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Локальная проверка интеграции PayAnyWay:
 * платёжная ссылка, подпись уведомления и
 * подтверждение оплаты по реальной PostgreSQL.
 *
 * Внешние запросы не выполняются.
 */
@SpringBootTest(properties = "crm.enabled=false")
@ActiveProfiles("test")
class PayAnyWayLocalIntegrationTest {

    // Реквизиты из рабочего окружения.

    private static final String MERCHANT_ID =
            "56442833";

    private static final String INTEGRITY_CODE =
            "4342352352352423423";

    private static final String TEST_MODE =
            "1";

    private static final String PAYMENT_URL =
            "https://payanyway.ru/assistant.htm";

    private static final String SITE_URL =
            "https://remar.kz";

    private static final BigDecimal PRICE =
            new BigDecimal("990.00");

    private static final String EMAIL =
            "customer@example.com";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private ProductVariantRepository variantRepository;

    @Autowired
    private OrderPaymentService paymentService;

    @Autowired
    private CrmOutboxService outboxService;

    @Autowired
    private TransactionTemplate transactionTemplate;

    private Long orderId;

    @AfterEach
    void tearDown() {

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

        orderId = null;
    }

    // ==========================================
    // ПЛАТЁЖНАЯ ССЫЛКА
    // ==========================================

    @Test
    void paymentUrlContainsValidPayAnyWaySignature() {

        orderId = createOrder();

        Order order = orderRepository
                .findById(orderId)
                .orElseThrow();

        PayAnyWayPaymentService service =
                new PayAnyWayPaymentService(
                        true,
                        MERCHANT_ID,
                        INTEGRITY_CODE,
                        TEST_MODE,
                        PAYMENT_URL,
                        SITE_URL,
                        "",
                        ""
                );

        String url = service.createPaymentUrl(order);

        assertThat(url)
                .startsWith(PAYMENT_URL + "?");

        Map<String, String> params = parseQuery(url);

        assertThat(params.get("MNT_ID"))
                .isEqualTo(MERCHANT_ID);

        assertThat(params.get("MNT_TRANSACTION_ID"))
                .isEqualTo(order.getOrderNumber());

        assertThat(params.get("MNT_AMOUNT"))
                .isEqualTo("990.00");

        assertThat(params.get("MNT_CURRENCY_CODE"))
                .isEqualTo("RUB");

        assertThat(params.get("MNT_SUBSCRIBER_ID"))
                .isEqualTo(EMAIL);

        assertThat(params.get("MNT_TEST_MODE"))
                .isEqualTo(TEST_MODE);

        assertThat(params.get("MNT_SUCCESS_URL"))
                .isEqualTo(SITE_URL + "/checkout/order");

        assertThat(params.get("MNT_FAIL_URL"))
                .isEqualTo(SITE_URL + "/order-check?payment=failed");

        // Подпись сверяем независимой реализацией MD5.

        assertThat(params.get("MNT_SIGNATURE"))
                .isEqualTo(md5(
                        MERCHANT_ID
                                + order.getOrderNumber()
                                + "990.00"
                                + "RUB"
                                + EMAIL
                                + TEST_MODE
                                + INTEGRITY_CODE
                ));
    }

    // ==========================================
    // УВЕДОМЛЕНИЕ ОБ ОПЛАТЕ
    // ==========================================

    @Test
    void notificationConfirmsPaymentAndQueuesCrmUpdate() {

        orderId = createOrder();

        String orderNumber = orderNumber();

        assertThat(outboxState()).isEqualTo("PENDING");
        assertThat(revision()).isEqualTo(1L);

        String operationId = "OP-" + UUID.randomUUID();

        Map<String, String> params = payParams(
                orderNumber,
                "990.00",
                operationId
        );

        assertThat(notificationService()
                .processPayNotification(params))
                .isTrue();

        // =====================================
        // ЗАКАЗ ОПЛАЧЕН
        // =====================================

        assertThat(status())
                .isEqualTo("COMPLETED");

        assertThat(isNotNull("paid_at"))
                .isTrue();

        assertThat(operationIdOfOrder())
                .isEqualTo(operationId);

        // =====================================
        // ОЧЕРЕДЬ CRM ОБНОВЛЕНА
        // =====================================

        assertThat(outboxState())
                .isEqualTo("PENDING");

        assertThat(revision())
                .isEqualTo(2L);

        // =====================================
        // ПОВТОРНОЕ УВЕДОМЛЕНИЕ
        // =====================================

        assertThat(notificationService()
                .processPayNotification(params))
                .isFalse();

        assertThat(revision())
                .isEqualTo(2L);
    }

    // ==========================================
    // ОТКЛОНЕНИЕ УВЕДОМЛЕНИЙ
    // ==========================================

    @Test
    void notificationWithBrokenSignatureIsRejected() {

        orderId = createOrder();

        Map<String, String> params = payParams(
                orderNumber(),
                "990.00",
                "OP-" + UUID.randomUUID()
        );

        params.put(
                "MNT_SIGNATURE",
                md5("broken-signature")
        );

        assertThatThrownBy(() ->
                notificationService()
                        .processPayNotification(params)
        )
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("подпись");

        assertNotPaid();
    }

    @Test
    void notificationWithWrongAmountIsRejected() {

        orderId = createOrder();

        Map<String, String> params = payParams(
                orderNumber(),
                "1.00",
                "OP-" + UUID.randomUUID()
        );

        assertThatThrownBy(() ->
                notificationService()
                        .processPayNotification(params)
        )
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Сумма платежа");

        assertNotPaid();
    }

    @Test
    void notificationWithWrongMerchantIsRejected() {

        orderId = createOrder();

        Map<String, String> params = payParams(
                "11111111",
                orderNumber(),
                "990.00",
                "OP-" + UUID.randomUUID()
        );

        assertThatThrownBy(() ->
                notificationService()
                        .processPayNotification(params)
        )
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("бизнес-счёт");

        assertNotPaid();
    }

    // ==========================================
    // ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ
    // ==========================================

    private PayAnyWayNotificationService notificationService() {

        return new PayAnyWayNotificationService(
                new PayAnyWaySignatureService(
                        INTEGRITY_CODE
                ),
                paymentService,
                orderRepository,
                true,
                MERCHANT_ID,
                TEST_MODE
        );
    }

    private void assertNotPaid() {

        assertThat(status())
                .isEqualTo("PENDING_PAYMENT");

        assertThat(isNotNull("paid_at"))
                .isFalse();

        assertThat(outboxState())
                .isEqualTo("PENDING");

        assertThat(revision())
                .isEqualTo(1L);
    }

    /**
     * Параметры уведомления PayAnyWay
     * с корректной подписью.
     */
    private Map<String, String> payParams(
            String orderNumber,
            String amount,
            String operationId
    ) {

        return payParams(
                MERCHANT_ID,
                orderNumber,
                amount,
                operationId
        );
    }

    private Map<String, String> payParams(
            String merchantId,
            String orderNumber,
            String amount,
            String operationId
    ) {

        Map<String, String> params = new HashMap<>();

        params.put("MNT_ID", merchantId);
        params.put("MNT_TRANSACTION_ID", orderNumber);
        params.put("MNT_OPERATION_ID", operationId);
        params.put("MNT_AMOUNT", amount);
        params.put("MNT_CURRENCY_CODE", "RUB");
        params.put("MNT_SUBSCRIBER_ID", EMAIL);
        params.put("MNT_TEST_MODE", TEST_MODE);

        params.put(
                "MNT_SIGNATURE",
                md5(
                        merchantId
                                + orderNumber
                                + operationId
                                + amount
                                + "RUB"
                                + EMAIL
                                + TEST_MODE
                                + INTEGRITY_CODE
                )
        );

        return params;
    }

    private Map<String, String> parseQuery(String url) {

        Map<String, String> params = new HashMap<>();

        String query = URI.create(url).getRawQuery();

        for (String pair : query.split("&")) {

            int separator = pair.indexOf('=');

            assertThat(separator)
                    .as("Некорректная пара параметров: " + pair)
                    .isGreaterThan(0);

            params.put(
                    URLDecoder.decode(
                            pair.substring(0, separator),
                            StandardCharsets.UTF_8
                    ),
                    URLDecoder.decode(
                            pair.substring(separator + 1),
                            StandardCharsets.UTF_8
                    )
            );
        }

        return params;
    }

    private Long createOrder() {

        ProductVariant variant = variantRepository
                .findAll()
                .stream()
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "В тестовой базе нет тарифов"
                ));

        return transactionTemplate.execute(status -> {

            Order order = new Order();

            order.setOrderNumber(
                    "TEST-" + UUID.randomUUID()
                            .toString()
                            .substring(0, 12)
            );

            order.setEmail(EMAIL);
            order.setProductVariant(variant);
            order.setTotalPrice(PRICE);

            order.setProductName("ChatGPT Plus");
            order.setVariantName("1 месяц");

            order.setStatus(OrderStatus.PENDING_PAYMENT);
            order.setIdempotencyKey(UUID.randomUUID());

            Order saved = orderRepository.saveAndFlush(order);

            outboxService.enqueue(saved.getId());

            return saved.getId();
        });
    }

    private String orderNumber() {

        return jdbcTemplate.queryForObject("""
                SELECT order_number
                FROM orders
                WHERE id = ?
                """, String.class, orderId);
    }

    private String status() {

        return jdbcTemplate.queryForObject("""
                SELECT status
                FROM orders
                WHERE id = ?
                """, String.class, orderId);
    }

    private Boolean isNotNull(String column) {

        return jdbcTemplate.queryForObject(
                "SELECT " + column + " IS NOT NULL"
                        + " FROM orders WHERE id = ?",
                Boolean.class,
                orderId
        );
    }

    private String operationIdOfOrder() {

        return jdbcTemplate.queryForObject("""
                SELECT payanyway_operation_id
                FROM orders
                WHERE id = ?
                """, String.class, orderId);
    }

    private String outboxState() {

        return jdbcTemplate.queryForObject("""
                SELECT state
                FROM crm_outbox
                WHERE order_id = ?
                """, String.class, orderId);
    }

    private Long revision() {

        return jdbcTemplate.queryForObject("""
                SELECT revision
                FROM crm_outbox
                WHERE order_id = ?
                """, Long.class, orderId);
    }

    // Независимая реализация MD5 PayAnyWay

    private static String md5(String value) {

        try {

            MessageDigest digest =
                    MessageDigest.getInstance("MD5");

            return HexFormat.of().formatHex(
                    digest.digest(
                            value.getBytes(
                                    StandardCharsets.UTF_8
                            )
                    )
            );

        } catch (Exception exception) {

            throw new IllegalStateException(
                    "MD5 недоступен",
                    exception
            );
        }
    }
}
