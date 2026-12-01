
package com.digitalstore.service;

import com.digitalstore.entity.Order;
import com.digitalstore.enums.OrderStatus;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

@Service
public class PayAnyWayPaymentService {

    private static final String CURRENCY = "RUB";
    private static final int MAX_MERCHANT_ID_LENGTH = 20;
    private static final int MAX_TRANSACTION_ID_LENGTH = 255;
    private static final int MAX_SUBSCRIBER_ID_LENGTH = 64;

    // Одна позиция чека PayAnyWay не может стоить больше.
    private static final BigDecimal MAX_PAYMENT_AMOUNT =
            new BigDecimal("42949672.95");

    private final boolean enabled;
    private final String merchantId;
    private final String integrityCode;
    private final String testMode;
    private final String paymentUrl;
    private final String siteBaseUrl;
    private final String successUrl;
    private final String failUrl;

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
            String paymentUrl,

            @Value("${app.site.base-url:http://localhost:8080}")
            String siteBaseUrl,

            @Value("${payanyway.success-url:}")
            String successUrl,

            @Value("${payanyway.fail-url:}")
            String failUrl
    ) {
        this.enabled = enabled;
        this.merchantId = merchantId;
        this.integrityCode = integrityCode;
        this.testMode = testMode;
        this.paymentUrl = paymentUrl;
        this.siteBaseUrl = siteBaseUrl;
        this.successUrl = successUrl;
        this.failUrl = failUrl;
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

        if (transactionId == null
                || transactionId.isBlank()
                || transactionId.length() > MAX_TRANSACTION_ID_LENGTH
                || subscriberId == null
                || subscriberId.isBlank()
                || subscriberId.length() > MAX_SUBSCRIBER_ID_LENGTH) {

            throw new IllegalStateException(
                    "Недостаточно данных заказа для оплаты"
            );
        }

        BigDecimal totalPrice = order.getTotalPrice();

        if (totalPrice == null
                || totalPrice.signum() <= 0
                || totalPrice.compareTo(MAX_PAYMENT_AMOUNT) > 0) {
            throw new IllegalStateException(
                    "Некорректная сумма заказа"
            );
        }

        // Сумма строго с двумя знаками после точки
        String amount;

        try {
            amount = totalPrice
                    .setScale(2, RoundingMode.UNNECESSARY)
                    .toPlainString();
        } catch (ArithmeticException exception) {
            throw new IllegalStateException(
                    "Некорректная точность суммы заказа",
                    exception
            );
        }

        // Формируем подпись PayAnyWay
        String signature = generateSignature(
                transactionId,
                amount,
                subscriberId
        );

        String description =
                "Оплата заказа " + transactionId + " в REMAR";

        // PayAnyWay должен знать, куда вернуть покупателя
        // после успешной и неуспешной оплаты.
        String resolvedSuccessUrl = resolveReturnUrl(
                successUrl,
                "/checkout/order"
        );

        String resolvedFailUrl = resolveReturnUrl(
                failUrl,
                "/order-check?payment=failed"
        );

        validateReturnUrl(resolvedSuccessUrl, "success");
        validateReturnUrl(resolvedFailUrl, "fail");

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
                .queryParam("MNT_SUCCESS_URL", resolvedSuccessUrl)
                .queryParam("MNT_FAIL_URL", resolvedFailUrl)
                .queryParam("MNT_SIGNATURE", signature)
                .build()
                .encode(StandardCharsets.UTF_8)
                .toUriString();
    }

    // ==========================================
    // URL ВОЗВРАТА ПОКУПАТЕЛЯ
    // ==========================================

    private String resolveReturnUrl(
            String configuredUrl,
            String defaultPath
    ) {

        if (configuredUrl != null
                && !configuredUrl.isBlank()) {

            return configuredUrl.trim();
        }

        String baseUrl = siteBaseUrl == null
                ? ""
                : siteBaseUrl.trim();

        while (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(
                    0,
                    baseUrl.length() - 1
            );
        }

        if (baseUrl.isBlank()) {
            throw new IllegalStateException(
                    "Не настроен адрес сайта для возврата"
            );
        }

        return baseUrl + defaultPath;
    }

    private void validateReturnUrl(
            String url,
            String name
    ) {

        if (url == null || url.isBlank()) {

            throw new IllegalStateException(
                    "Некорректный URL возврата PayAnyWay: " + name
            );
        }

        try {

            URI uri = URI.create(url);

            boolean http = "http".equalsIgnoreCase(
                    uri.getScheme()
            );

            boolean https = "https".equalsIgnoreCase(
                    uri.getScheme()
            );

            if ((!http && !https)
                    || uri.getHost() == null) {

                throw new IllegalStateException(
                        "Некорректный URL возврата PayAnyWay: " + name
                );
            }

        } catch (IllegalArgumentException exception) {

            throw new IllegalStateException(
                    "Некорректный URL возврата PayAnyWay: " + name,
                    exception
            );
        }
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

        if (merchantId == null
                || merchantId.isBlank()
                || merchantId.length() > MAX_MERCHANT_ID_LENGTH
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
