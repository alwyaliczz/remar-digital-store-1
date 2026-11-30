
package com.digitalstore.service;

import com.digitalstore.entity.Order;
import com.digitalstore.enums.OrderStatus;

import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.*;

class CrmWebhookHttpTest {

    private static final String ACCOUNT_ID =
            "123e4567-e89b-12d3-a456-426614174000";

    private static final String SECRET =
            "local-test-secret-123";

    private HttpServer server;
    private JsonMapper mapper;

    private final AtomicReference<byte[]> receivedBody =
            new AtomicReference<>();

    private final AtomicReference<String> receivedSignature =
            new AtomicReference<>();

    private final AtomicReference<String> receivedMethod =
            new AtomicReference<>();

    private final AtomicReference<String> receivedQuery =
            new AtomicReference<>();

    private final AtomicReference<String> receivedRequestId =
            new AtomicReference<>();

    @BeforeEach
    void setUp() throws Exception {

        mapper = JsonMapper.builder().build();

        // Слушаем только локальный интерфейс.
        // Порт 0 = ОС выбирает свободный порт.

        server = HttpServer.create(
                new InetSocketAddress("127.0.0.1", 0),
                0
        );

        server.createContext(
                "/api/webhooks/site",
                exchange -> {

                    byte[] body =
                            exchange.getRequestBody()
                                    .readAllBytes();

                    String signature = exchange
                            .getRequestHeaders()
                            .getFirst("X-Remar-Signature");

                    receivedBody.set(body);
                    receivedSignature.set(signature);

                    receivedMethod.set(
                            exchange.getRequestMethod()
                    );

                    receivedQuery.set(
                            exchange.getRequestURI()
                                    .getRawQuery()
                    );

                    receivedRequestId.set(
                            exchange.getRequestHeaders()
                                    .getFirst("X-Request-Id")
                    );

                    // Вычисляем подпись независимо
                    // от реализации CrmWebhookClient.

                    boolean valid = signature != null
                            && signature.equals(
                            expectedSignature(body)
                    );

                    byte[] response = (
                            valid
                                    ? "{\"ok\":true,\"status\":\"created\"}"
                                    : "{\"error\":{\"code\":\"invalid_signature\"}}"
                    ).getBytes(StandardCharsets.UTF_8);

                    exchange.getResponseHeaders().set(
                            "Content-Type",
                            "application/json"
                    );

                    exchange.sendResponseHeaders(
                            valid ? 202 : 401,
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
    }

    @Test
    void sendsValidOrderToLocalCrm() throws Exception {

        CrmWebhookClient client =
                new CrmWebhookClient(
                        mapper,
                        true,
                        "https://crm.emaily.space/api/webhooks/site",
                        ACCOUNT_ID,
                        SECRET,
                        "Asia/Almaty"
                );

        // Тестовый заказ — без PostgreSQL

        Order order = new Order();

        order.setOrderNumber("TEST-0001");
        order.setProductName("ChatGPT Plus");
        order.setVariantName("1 месяц");
        order.setTotalPrice(new BigDecimal("990.00"));
        order.setEmail("customer@example.com");
        order.setStatus(OrderStatus.PENDING_PAYMENT);
        order.setCreatedAt(
                LocalDateTime.of(2026, 11, 17, 15, 30)
        );

        byte[] payload = client.buildPayload(order);

        URI localCrm = URI.create(
                "http://127.0.0.1:"
                        + server.getAddress().getPort()
                        + "/api/webhooks/site?account_id="
                        + ACCOUNT_ID
        );

        CrmWebhookClient.CrmResponse response =
                client.sendTo(localCrm, payload);

        // =====================================
        // HTTP
        // =====================================

        assertThat(response.statusCode())
                .isEqualTo(202);

        assertThat(receivedMethod.get())
                .isEqualTo("POST");

        assertThat(receivedQuery.get())
                .isEqualTo("account_id=" + ACCOUNT_ID);

        assertThat(receivedRequestId.get())
                .isNotBlank();

        // =====================================
        // ПОДПИСЬ
        // =====================================

        assertThat(receivedSignature.get())
                .isEqualTo(expectedSignature(payload));

        assertThat(receivedBody.get())
                .isEqualTo(payload);

        // =====================================
        // JSON
        // =====================================

        JsonNode json = mapper.readTree(
                receivedBody.get()
        );

        assertThat(json.get("order_number").asText())
                .isEqualTo("TEST-0001");

        assertThat(json.get("product_name").asText())
                .isEqualTo("ChatGPT Plus");

        assertThat(json.get("plan_name").asText())
                .isEqualTo("1 месяц");

        assertThat(json.get("amount").asText())
                .isEqualTo("990.00");

        assertThat(json.get("currency").asText())
                .isEqualTo("RUB");

        assertThat(json.get("customer_email").asText())
                .isEqualTo("customer@example.com");

        assertThat(json.get("payment_status").asText())
                .isEqualTo("pending");

        assertThat(json.get("created_at").asText())
                .isEqualTo("2026-11-17T15:30+05:00");

        assertThat(json.get("paid_at").isNull())
                .isTrue();
    }

    // Независимая проверка HMAC-SHA256

    private static String expectedSignature(
            byte[] body
    ) throws java.io.IOException {

        try {

            Mac mac = Mac.getInstance("HmacSHA256");

            mac.init(new SecretKeySpec(
                    SECRET.getBytes(StandardCharsets.UTF_8),
                    "HmacSHA256"
            ));

            return "sha256="
                    + HexFormat.of().formatHex(
                    mac.doFinal(body)
            );

        } catch (Exception exception) {

            throw new java.io.IOException(
                    "Ошибка тестовой подписи",
                    exception
            );
        }
    }
}
