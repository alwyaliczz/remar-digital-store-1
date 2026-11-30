
package com.digitalstore.service;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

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
}
