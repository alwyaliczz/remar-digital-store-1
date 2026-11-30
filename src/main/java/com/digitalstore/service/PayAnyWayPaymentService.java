
package com.digitalstore.service;

import com.digitalstore.entity.Order;
import com.digitalstore.enums.OrderStatus;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

@Service
public class PayAnyWayPaymentService {

    private static final String CURRENCY = "RUB";

    private final boolean enabled;
    private final String merchantId;
    private final String integrityCode;
    private final String testMode;
    private final String paymentUrl;

    public PayAnyWayPaymentService(
            @Value("${payanyway.enabled:false}")
            boolean enabled,

            @Value("${payanyway.merchant-id:}")
            String merchantId,

            @Value("${payanyway.integrity-code:}")
            String integrityCode,

            @Value("${payanyway.test-mode:1}")
            String testMode,

            @Value("${payanyway.payment-url}")
            String paymentUrl
    ) {
        this.enabled = enabled;
        this.merchantId = merchantId;
        this.integrityCode = integrityCode;
        this.testMode = testMode;
        this.paymentUrl = paymentUrl;
    }

    // ==========================================
    // ФОРМИРОВАНИЕ ПЛАТЁЖНОЙ ССЫЛКИ
    // ==========================================

    public String createPaymentUrl(Order order) {

        validateConfiguration();

        if (order == null) {
            throw new IllegalArgumentException(
                    "Заказ не указан"
            );
        }

        // Оплачивать можно только ожидающий заказ
        if (order.getStatus() != OrderStatus.PENDING_PAYMENT) {
            throw new IllegalStateException(
                    "Заказ недоступен для оплаты"
            );
        }

        String transactionId = order.getOrderNumber();
        String subscriberId = order.getEmail();

        BigDecimal totalPrice = order.getTotalPrice();

        if (totalPrice == null
                || totalPrice.signum() <= 0) {
            throw new IllegalStateException(
                    "Некорректная сумма заказа"
            );
        }

        // Сумма строго с двумя знаками после точки
        String amount = totalPrice
                .setScale(2, RoundingMode.UNNECESSARY)
                .toPlainString();

        // Формируем подпись PayAnyWay
        String signature = generateSignature(
                transactionId,
                amount,
                subscriberId
        );

        String description =
                "Оплата заказа " + transactionId + " в REMAR";

        // Формируем URL платёжной страницы
        return UriComponentsBuilder
                .fromUriString(paymentUrl)
                .queryParam("MNT_ID", merchantId)
                .queryParam("MNT_TRANSACTION_ID", transactionId)
                .queryParam("MNT_AMOUNT", amount)
                .queryParam("MNT_CURRENCY_CODE", CURRENCY)
                .queryParam("MNT_SUBSCRIBER_ID", subscriberId)
                .queryParam("MNT_TEST_MODE", testMode)
                .queryParam("MNT_DESCRIPTION", description)
                .queryParam("MNT_SIGNATURE", signature)
                .build()
                .encode(StandardCharsets.UTF_8)
                .toUriString();
    }

    // ==========================================
    // ПОДПИСЬ ПЛАТЁЖНОЙ ФОРМЫ
    // ==========================================

    private String generateSignature(
            String transactionId,
            String amount,
            String subscriberId
    ) {

        String data =
                merchantId
                        + transactionId
                        + amount
                        + CURRENCY
                        + subscriberId
                        + testMode
                        + integrityCode;

        return md5(data);
    }

    // ==========================================
    // MD5
    // ==========================================

    private String md5(String value) {

        try {

            MessageDigest digest =
                    MessageDigest.getInstance("MD5");

            byte[] hash = digest.digest(
                    value.getBytes(StandardCharsets.UTF_8)
            );

            return HexFormat.of().formatHex(hash);

        } catch (NoSuchAlgorithmException exception) {

            throw new IllegalStateException(
                    "Алгоритм MD5 недоступен",
                    exception
            );
        }
    }

    // ==========================================
    // ПРОВЕРКА КОНФИГУРАЦИИ
    // ==========================================

    private void validateConfiguration() {

        if (!enabled) {
            throw new IllegalStateException(
                    "Интеграция PayAnyWay отключена"
            );
        }

        if (merchantId == null || merchantId.isBlank()
                || integrityCode == null
                || integrityCode.isBlank()) {

            throw new IllegalStateException(
                    "Не настроены реквизиты PayAnyWay"
            );
        }

        if (!"0".equals(testMode)
                && !"1".equals(testMode)) {

            throw new IllegalStateException(
                    "Некорректный режим PayAnyWay"
            );
        }

        if (paymentUrl == null
                || !paymentUrl.startsWith("https://")) {

            throw new IllegalStateException(
                    "Некорректный адрес платёжной формы"
            );
        }
    }
}
