package com.digitalstore.service;

import com.digitalstore.entity.Order;
import com.digitalstore.enums.OrderStatus;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PayAnyWayPaymentServiceTest {

    private static final String PAYMENT_URL =
            "https://payanyway.ru/assistant.htm";

    private PayAnyWayPaymentService service;
    private Order order;

    @BeforeEach
    void setUp() {

        service = createService(
                true,
                "https://shop.example/",
                "",
                ""
        );

        order = new Order();
        order.setOrderNumber("DS-TEST123");
        order.setEmail("test@example.com");
        order.setTotalPrice(new BigDecimal("990.00"));
        order.setStatus(OrderStatus.PENDING_PAYMENT);
    }

    private PayAnyWayPaymentService createService(
            boolean enabled,
            String siteBaseUrl,
            String successUrl,
            String failUrl
    ) {

        return new PayAnyWayPaymentService(
                enabled,
                "12345678",
                "QWERTY",
                "1",
                PAYMENT_URL,
                siteBaseUrl,
                successUrl,
                failUrl
        );
    }

    // ==========================================
    // ФОРМИРОВАНИЕ ПЛАТЁЖНОЙ ССЫЛКИ
    // ==========================================

    @Test
    void buildsSignedPaymentUrlWithReturnUrls() {

        String url = service.createPaymentUrl(order);

        Map<String, String> params = queryParams(url);

        assertThat(url).startsWith(PAYMENT_URL + "?");

        assertThat(params.get("MNT_ID"))
                .isEqualTo("12345678");

        assertThat(params.get("MNT_TRANSACTION_ID"))
                .isEqualTo("DS-TEST123");

        assertThat(params.get("MNT_AMOUNT"))
                .isEqualTo("990.00");

        assertThat(params.get("MNT_CURRENCY_CODE"))
                .isEqualTo("RUB");

        assertThat(params.get("MNT_SUBSCRIBER_ID"))
                .isEqualTo("test@example.com");

        assertThat(params.get("MNT_TEST_MODE"))
                .isEqualTo("1");

        assertThat(params.get("MNT_DESCRIPTION"))
                .isEqualTo("Оплата заказа DS-TEST123 в REMAR");

        assertThat(params.get("MNT_SUCCESS_URL"))
                .isEqualTo("https://shop.example/checkout/order");

        assertThat(params.get("MNT_FAIL_URL"))
                .isEqualTo(
                        "https://shop.example/order-check?payment=failed"
                );

        // md5("12345678" + "DS-TEST123" + "990.00" + "RUB"
        //     + "test@example.com" + "1" + "QWERTY")
        assertThat(params.get("MNT_SIGNATURE"))
                .isEqualTo("aa0eba51a635a12eaf473e8c17e5aa0b");
    }

    @Test
    void explicitReturnUrlsOverrideDefaults() {

        PayAnyWayPaymentService custom = createService(
                true,
                "https://shop.example/",
                "https://shop.example/success?source=payanyway",
                "https://shop.example/fail"
        );

        Map<String, String> params =
                queryParams(custom.createPaymentUrl(order));

        assertThat(params.get("MNT_SUCCESS_URL"))
                .isEqualTo(
                        "https://shop.example/success?source=payanyway"
                );

        assertThat(params.get("MNT_FAIL_URL"))
                .isEqualTo("https://shop.example/fail");
    }

    @Test
    void relativeReturnUrlIsRejected() {

        PayAnyWayPaymentService invalid = createService(
                true,
                "https://shop.example",
                "/checkout/order",
                ""
        );

        assertThatThrownBy(() ->
                invalid.createPaymentUrl(order)
        ).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void disabledIntegrationIsRejected() {

        PayAnyWayPaymentService disabled = createService(
                false,
                "https://shop.example",
                "",
                ""
        );

        assertThatThrownBy(() ->
                disabled.createPaymentUrl(order)
        ).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void completedOrderCannotBePaidAgain() {

        order.setStatus(OrderStatus.COMPLETED);

        assertThatThrownBy(() ->
                service.createPaymentUrl(order)
        ).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void amountAbovePayAnyWayItemLimitIsRejected() {

        order.setTotalPrice(new BigDecimal("42949672.96"));

        assertThatThrownBy(() ->
                service.createPaymentUrl(order)
        ).isInstanceOf(IllegalStateException.class);
    }

    // ==========================================
    // РАЗБОР QUERY-ПАРАМЕТРОВ
    // ==========================================

    private static Map<String, String> queryParams(
            String url
    ) {

        String query = URI.create(url).getRawQuery();

        Map<String, String> result =
                new LinkedHashMap<>();

        for (String pair : query.split("&")) {

            int separator = pair.indexOf('=');

            String name = URLDecoder.decode(
                    pair.substring(0, separator),
                    StandardCharsets.UTF_8
            );

            String value = URLDecoder.decode(
                    pair.substring(separator + 1),
                    StandardCharsets.UTF_8
            );

            result.put(name, value);
        }

        return result;
    }
}
