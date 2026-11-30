
package com.digitalstore.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;

@Service
public class PayAnyWaySignatureService {

    private final String integrityCode;

    public PayAnyWaySignatureService(
            @Value("${payanyway.integrity-code:}")
            String integrityCode
    ) {
        this.integrityCode = integrityCode;
    }

    // ==========================================
    // ПРОВЕРКА ПОДПИСИ CHECK URL
    // ==========================================

    public boolean verifyCheckSignature(
            Map<String, String> params
    ) {

        if (!hasValidConfiguration()
                || !hasRequired(params,
                "MNT_COMMAND",
                "MNT_ID",
                "MNT_TRANSACTION_ID",
                "MNT_CURRENCY_CODE",
                "MNT_TEST_MODE",
                "MNT_SIGNATURE")) {
            return false;
        }

        if (!"CHECK".equals(params.get("MNT_COMMAND"))) {
            return false;
        }

        String source =
                value(params, "MNT_COMMAND")
                        + value(params, "MNT_ID")
                        + value(params, "MNT_TRANSACTION_ID")
                        + value(params, "MNT_OPERATION_ID")
                        + value(params, "MNT_AMOUNT")
                        + value(params, "MNT_CURRENCY_CODE")
                        + value(params, "MNT_SUBSCRIBER_ID")
                        + value(params, "MNT_TEST_MODE")
                        + integrityCode;

        return matchesSignature(
                source,
                params.get("MNT_SIGNATURE")
        );
    }

    // ==========================================
    // ПРОВЕРКА ПОДПИСИ PAY URL
    // ==========================================

    public boolean verifyPaySignature(
            Map<String, String> params
    ) {

        if (!hasValidConfiguration()
                || !hasRequired(params,
                "MNT_ID",
                "MNT_TRANSACTION_ID",
                "MNT_OPERATION_ID",
                "MNT_AMOUNT",
                "MNT_CURRENCY_CODE",
                "MNT_SUBSCRIBER_ID",
                "MNT_TEST_MODE",
                "MNT_SIGNATURE")) {
            return false;
        }

        String source =
                value(params, "MNT_ID")
                        + value(params, "MNT_TRANSACTION_ID")
                        + value(params, "MNT_OPERATION_ID")
                        + value(params, "MNT_AMOUNT")
                        + value(params, "MNT_CURRENCY_CODE")
                        + value(params, "MNT_SUBSCRIBER_ID")
                        + value(params, "MNT_TEST_MODE")
                        + integrityCode;

        return matchesSignature(
                source,
                params.get("MNT_SIGNATURE")
        );
    }

    // ==========================================
    // ПОДПИСЬ ОТВЕТА СЕРВЕРА
    // ==========================================

    public String generateResponseSignature(
            String resultCode,
            String merchantId,
            String transactionId
    ) {

        if (!hasValidConfiguration()) {
            throw new IllegalStateException(
                    "PayAnyWay не настроен"
            );
        }

        return md5(
                resultCode
                        + merchantId
                        + transactionId
                        + integrityCode
        );
    }

    // ==========================================
    // ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ
    // ==========================================

    private boolean hasValidConfiguration() {
        return integrityCode != null
                && !integrityCode.isBlank();
    }

    private boolean hasRequired(
            Map<String, String> params,
            String... keys
    ) {

        if (params == null) {
            return false;
        }

        for (String key : keys) {

            String value = params.get(key);

            if (value == null || value.isBlank()) {
                return false;
            }
        }

        return true;
    }

    private String value(
            Map<String, String> params,
            String key
    ) {
        return params.getOrDefault(key, "");
    }

    private boolean matchesSignature(
            String source,
            String receivedSignature
    ) {

        if (receivedSignature == null
                || !receivedSignature.matches(
                "(?i)[0-9a-f]{32}"
        )) {
            return false;
        }

        byte[] expected = HexFormat.of()
                .parseHex(md5(source));

        byte[] received = HexFormat.of()
                .parseHex(receivedSignature.toLowerCase(
                        java.util.Locale.ROOT
                ));

        return MessageDigest.isEqual(
                expected,
                received
        );
    }

    private String md5(String source) {

        try {

            MessageDigest digest =
                    MessageDigest.getInstance("MD5");

            byte[] hash = digest.digest(
                    source.getBytes(StandardCharsets.UTF_8)
            );

            return HexFormat.of().formatHex(hash);

        } catch (NoSuchAlgorithmException exception) {

            throw new IllegalStateException(
                    "MD5 недоступен",
                    exception
            );
        }
    }
}
