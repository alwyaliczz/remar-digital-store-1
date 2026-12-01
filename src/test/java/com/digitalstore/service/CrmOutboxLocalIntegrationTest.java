
package com.digitalstore.service;

import com.digitalstore.entity.Order;
import com.digitalstore.entity.ProductVariant;
import com.digitalstore.enums.OrderStatus;
import com.digitalstore.repository.OrderRepository;
import com.digitalstore.repository.ProductVariantRepository;

import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Локальная проверка связки
 * PostgreSQL -> crm_outbox -> CrmOutboxProcessor -> HTTP.
 *
 * Вместо crm.emaily.space поднимается локальный сервер,
 * который проверяет HMAC-подпись так же, как CRM.
 * Внешних запросов тест не делает.
 */
@SpringBootTest(properties = "crm.enabled=false")
@ActiveProfiles("test")
class CrmOutboxLocalIntegrationTest {

    // Реквизиты рабочего окружения.
    // Для локального сервера важен только секрет,
    // остальное должно проходить валидацию клиента.

    private static final String ACCOUNT_ID =
            "35fbfc93-6ff8-4ca0-b3e7-032bf4a5e057";

    // Секрет сверен с CRM (ТЗ §1).
    // Прежнее значение содержало опечатки OCR
    // (O вместо 0, j вместо i, U0NJD вместо UDuD1)
    // и давало 401 invalid_signature.
    private static final String SECRET =
            "Op_JE8C4c24-KGfKOWM0_2y_RSL6Kua_6GyRhTDhR9G6CcjAgi3_UDuD1UMjBUBQ";

    private static final String WRONG_SECRET =
            "wrong-secret-for-local-test";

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
    private CrmOutboxService outboxService;

    @Autowired
    private OrderPaymentService paymentService;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private JsonMapper jsonMapper;

    private HttpServer server;

    private final AtomicInteger requestCount =
            new AtomicInteger();

    private final AtomicReference<byte[]> receivedBody =
            new AtomicReference<>();

    private final AtomicReference<String> receivedSignature =
            new AtomicReference<>();

    private final AtomicReference<String> receivedQuery =
            new AtomicReference<>();

    private final AtomicReference<String> receivedRequestId =
            new AtomicReference<>();

    private final AtomicReference<String> receivedContentType =
            new AtomicReference<>();

    private Long orderId;

    // ==========================================
    // ЛОКАЛЬНЫЙ АНАЛОГ CRM
    // ==========================================

    @BeforeEach
    void setUp() throws Exception {

        server = HttpServer.create(
                new InetSocketAddress("127.0.0.1", 0),
                0
        );

        server.createContext(
                "/api/webhooks/site",
                exchange -> {

                    byte[] body = exchange
                            .getRequestBody()
                            .readAllBytes();

                    String signature = exchange
                            .getRequestHeaders()
                            .getFirst("X-Remar-Signature");

                    requestCount.incrementAndGet();

                    receivedBody.set(body);
                    receivedSignature.set(signature);

                    receivedQuery.set(
                            exchange.getRequestURI()
                                    .getRawQuery()
                    );

                    receivedRequestId.set(
                            exchange.getRequestHeaders()
                                    .getFirst("X-Request-Id")
                    );

                    receivedContentType.set(
                            exchange.getRequestHeaders()
                                    .getFirst("Content-Type")
                    );

                    // Подпись проверяется независимо
                    // от реализации CrmWebhookClient.

                    boolean valid = signature != null
                            && signature.equals(
                            expectedSignature(body, SECRET)
                    );

                    String json;

                    int status;

                    if (!valid) {

                        status = 401;

                        json = "{\"error\":{\"code\":"
                                + "\"invalid_signature\","
                                + "\"message\":\"Invalid signature\"}}";

                    } else {

                        JsonNode payload =
                                jsonMapper.readTree(body);

                        boolean paid = "paid".equals(
                                payload.get("payment_status")
                                        .asText()
                        );

                        status = paid ? 200 : 202;

                        json = paid
                                ? "{\"ok\":true,\"status\":\"updated\"}"
                                : "{\"ok\":true,\"status\":\"created\"}";
                    }

                    byte[] response = json.getBytes(
                            StandardCharsets.UTF_8
                    );

                    exchange.getResponseHeaders().set(
                            "Content-Type",
                            "application/json"
                    );

                    exchange.sendResponseHeaders(
                            status,
                            response.length
                    );

                    try (var output =
                                 exchange.getResponseBody()) {

                        output.write(response);
                    }
                }
        );

        server.start();
    }

    @AfterEach
    void tearDown() {

        if (server != null) {
            server.stop(0);
        }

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
    // НОВЫЙ ЗАКАЗ: pending УХОДИТ В CRM
    // ==========================================

    @Test
    void pendingOrderIsSentToCrmAndMarkedSent()
            throws Exception {

        orderId = createOrder();

        assertThat(outboxState()).isEqualTo("PENDING");

        CrmOutboxProcessor processor = processor(SECRET);

        assertThat(processor.processOrder(orderId))
                .isTrue();

        // =====================================
        // СОСТОЯНИЕ ОЧЕРЕДИ
        // =====================================

        assertThat(outboxState())
                .isEqualTo("SENT");

        assertThat(intColumn("attempts"))
                .isEqualTo(1);

        assertThat(intColumn("last_http_status"))
                .isEqualTo(202);

        assertThat(isNotNull("sent_at"))
                .isTrue();

        // =====================================
        // HTTP-ЗАПРОС
        // =====================================

        assertThat(requestCount.get())
                .isEqualTo(1);

        assertThat(receivedQuery.get())
                .isEqualTo("account_id=" + ACCOUNT_ID);

        assertThat(receivedRequestId.get())
                .isNotBlank();

        assertThat(receivedContentType.get())
                .isEqualTo("application/json; charset=utf-8");

        assertThat(receivedSignature.get())
                .isEqualTo(
                        expectedSignature(
                                receivedBody.get(),
                                SECRET
                        )
                );

        // =====================================
        // ТЕЛО ЗАПРОСА
        // =====================================

        JsonNode payload = receivedPayload();

        assertThat(payload.get("order_number").asText())
                .startsWith("TEST-");

        assertThat(payload.get("amount").asText())
                .isEqualTo("990.00");

        assertThat(payload.get("currency").asText())
                .isEqualTo("RUB");

        assertThat(payload.get("customer_email").asText())
                .isEqualTo(EMAIL);

        assertThat(payload.get("payment_status").asText())
                .isEqualTo("pending");

        assertThat(payload.get("paid_at").isNull())
                .isTrue();

        // Дата создания приходит из PostgreSQL
        // и должна содержать часовой пояс.

        String createdAt =
                payload.get("created_at").asText();

        assertThat(OffsetDateTime.parse(createdAt).getOffset())
                .isNotNull();
    }

    // ==========================================
    // ОПЛАТА: ЗАКАЗ ОТПРАВЛЯЕТСЯ ПОВТОРНО
    // ==========================================

    @Test
    void paidOrderIsResentToCrm() throws Exception {

        orderId = createOrder();

        CrmOutboxProcessor processor = processor(SECRET);

        assertThat(processor.processOrder(orderId))
                .isTrue();

        assertThat(intColumn("last_http_status"))
                .isEqualTo(202);

        // Подтверждаем оплату так же,
        // как это делает PayAnyWay.

        String operationId = "OP-" + UUID.randomUUID();

        assertThat(
                paymentService.confirmVerifiedPayment(
                        orderId,
                        operationId
                )
        ).isTrue();

        // Заказ снова попадает в очередь,
        // но уже со статусом paid.

        assertThat(outboxState())
                .isEqualTo("PENDING");

        assertThat(longColumn("revision"))
                .isEqualTo(2L);

        assertThat(processor.processOrder(orderId))
                .isTrue();

        assertThat(outboxState())
                .isEqualTo("SENT");

        assertThat(intColumn("last_http_status"))
                .isEqualTo(200);

        assertThat(requestCount.get())
                .isEqualTo(2);

        JsonNode payload = receivedPayload();

        assertThat(payload.get("payment_status").asText())
                .isEqualTo("paid");

        assertThat(
                OffsetDateTime.parse(
                        payload.get("paid_at").asText()
                )
        ).isNotNull();

        // Уже отправленное задание повторно
        // не обрабатывается.

        assertThat(processor.processOrder(orderId))
                .isFalse();
    }

    // ==========================================
    // ОТКАЗ CRM: ЗАДАНИЕ УХОДИТ В DEAD
    // ==========================================

    @Test
    void rejectedOrderIsMarkedDeadWithCrmError()
            throws Exception {

        orderId = createOrder();

        CrmOutboxProcessor processor =
                processor(WRONG_SECRET);

        assertThat(processor.processOrder(orderId))
                .isTrue();

        assertThat(outboxState())
                .isEqualTo("DEAD");

        assertThat(intColumn("last_http_status"))
                .isEqualTo(401);

        // Тело ответа CRM должно попасть
        // в last_error для диагностики.

        String lastError = jdbcTemplate.queryForObject("""
                SELECT last_error
                FROM crm_outbox
                WHERE order_id = ?
                """, String.class, orderId);

        assertThat(lastError)
                .contains("401")
                .contains("invalid_signature");
    }

    // ==========================================
    // ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ
    // ==========================================

    /**
     * Отправляет данные на локальный сервер,
     * но использует настоящий payload и HMAC.
     */
    private CrmOutboxProcessor processor(String secret) {

        URI localCrm = URI.create(
                "http://127.0.0.1:"
                        + server.getAddress().getPort()
                        + "/api/webhooks/site?account_id="
                        + ACCOUNT_ID
        );

        CrmWebhookClient client = new CrmWebhookClient(
                jsonMapper,
                true,
                "https://crm.emaily.space/api/webhooks/site",
                ACCOUNT_ID,
                secret,
                "Asia/Almaty"
        ) {

            @Override
            public CrmResponse send(byte[] body)
                    throws Exception {

                return sendTo(localCrm, body);
            }
        };

        return new CrmOutboxProcessor(
                jdbcTemplate,
                orderRepository,
                client
        );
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

    private JsonNode receivedPayload() {

        return jsonMapper.readTree(
                receivedBody.get()
        );
    }

    private String outboxState() {

        return jdbcTemplate.queryForObject("""
                SELECT state
                FROM crm_outbox
                WHERE order_id = ?
                """, String.class, orderId);
    }

    private Integer intColumn(String column) {

        return jdbcTemplate.queryForObject(
                "SELECT " + column
                        + " FROM crm_outbox WHERE order_id = ?",
                Integer.class,
                orderId
        );
    }

    private Long longColumn(String column) {

        return jdbcTemplate.queryForObject(
                "SELECT " + column
                        + " FROM crm_outbox WHERE order_id = ?",
                Long.class,
                orderId
        );
    }

    private Boolean isNotNull(String column) {

        return jdbcTemplate.queryForObject(
                "SELECT " + column
                        + " IS NOT NULL FROM crm_outbox"
                        + " WHERE order_id = ?",
                Boolean.class,
                orderId
        );
    }

    // Независимая проверка HMAC-SHA256

    private static String expectedSignature(
            byte[] body,
            String secret
    ) {

        try {

            Mac mac = Mac.getInstance("HmacSHA256");

            mac.init(new SecretKeySpec(
                    secret.getBytes(StandardCharsets.UTF_8),
                    "HmacSHA256"
            ));

            return "sha256="
                    + HexFormat.of().formatHex(
                    mac.doFinal(body)
            );

        } catch (Exception exception) {

            throw new IllegalStateException(
                    "Ошибка тестовой подписи",
                    exception
            );
        }
    }
}
