
package com.digitalstore.service;

import com.digitalstore.entity.Order;
import com.digitalstore.enums.OrderStatus;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class CrmWebhookClientTest {

    @Test
    void generatesCorrectHmacSignature() {

        byte[] body = (
                "{\"order_number\":\"TEST-0001\"}"
        ).getBytes(StandardCharsets.UTF_8);

        String signature =
                CrmWebhookClient.sign(
                        body,
                        "test-secret"
                );

        assertThat(signature)
                .startsWith("sha256=")
                .hasSize(71);

        // Повторная подпись того же тела
        // и того же секрета должна совпадать
        assertThat(signature).isEqualTo(
                CrmWebhookClient.sign(
                        body,
                        "test-secret"
                )
        );
    }

    @Test
    void differentBodyProducesDifferentSignature() {

        String first = CrmWebhookClient.sign(
                "order-1".getBytes(StandardCharsets.UTF_8),
                "test-secret"
        );

        String second = CrmWebhookClient.sign(
                "order-2".getBytes(StandardCharsets.UTF_8),
                "test-secret"
        );

        assertThat(first).isNotEqualTo(second);
    }

    @Test
    void differentSecretProducesDifferentSignature() {

        byte[] body =
                "test".getBytes(StandardCharsets.UTF_8);

        String first = CrmWebhookClient.sign(
                body,
                "secret-one"
        );

        String second = CrmWebhookClient.sign(
                body,
                "secret-two"
        );

        assertThat(first).isNotEqualTo(second);
    }

    @Test
    void completedOrderPayloadContainsPaidStatusAndPaidAt() {

        JsonMapper mapper = JsonMapper.builder().build();

        CrmWebhookClient client = new CrmWebhookClient(
                mapper,
                true,
                "https://crm.emaily.space/api/webhooks/site",
                "123e4567-e89b-12d3-a456-426614174000",
                "test-secret",
                "Asia/Almaty"
        );

        Order order = new Order();

        order.setOrderNumber("TEST-PAID-1");
        order.setProductName("ChatGPT Plus");
        order.setVariantName("1 месяц");
        order.setTotalPrice(new BigDecimal("990.00"));
        order.setEmail("customer@example.com");
        order.setStatus(OrderStatus.COMPLETED);

        order.setCreatedAt(
                LocalDateTime.of(2026, 11, 17, 15, 30)
        );

        order.setPaidAt(
                OffsetDateTime.parse(
                        "2026-11-17T12:26:54+03:00"
                )
        );

        JsonNode payload = mapper.readTree(
                client.buildPayload(order)
        );

        assertThat(payload.get("payment_status").asText())
                .isEqualTo("paid");

        assertThat(payload.get("paid_at").asText())
                .isEqualTo("2026-11-17T12:26:54+03:00");

        assertThat(payload.get("created_at").asText())
                .isEqualTo("2026-11-17T15:30+05:00");
    }
}
