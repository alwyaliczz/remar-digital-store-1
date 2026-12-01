
package com.digitalstore.service;

import com.digitalstore.entity.Order;
import com.digitalstore.enums.OrderStatus;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import tools.jackson.databind.json.JsonMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import java.math.RoundingMode;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.ZoneId;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class CrmWebhookClient {

    private final JsonMapper jsonMapper;
    private final HttpClient httpClient;

    private final boolean enabled;
    private final String webhookUrl;
    private final String accountId;
    private final String webhookSecret;
    private final ZoneId orderTimeZone;

    public CrmWebhookClient(
            JsonMapper jsonMapper,

            @Value("${crm.enabled:false}")
            boolean enabled,

            @Value("${crm.webhook-url}")
            String webhookUrl,

            @Value("${crm.account-id:}")
            String accountId,

            @Value("${crm.webhook-secret:}")
            String webhookSecret,

            @Value("${app.order-time-zone:Asia/Almaty}")
            String orderTimeZone
    ) {
        this.jsonMapper = jsonMapper;
        this.enabled = enabled;
        this.webhookUrl = webhookUrl;
        this.accountId = accountId;
        this.webhookSecret = webhookSecret;
        this.orderTimeZone = ZoneId.of(orderTimeZone);

        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    // ==========================================
    // ФОРМИРОВАНИЕ JSON
    // ==========================================

    public byte[] buildPayload(Order order) {

        if (order.getCreatedAt() == null) {
            throw new IllegalStateException(
                    "У заказа отсутствует дата создания"
            );
        }

        Map<String, Object> payload =
                new LinkedHashMap<>();

        payload.put(
                "order_number",
                order.getOrderNumber()
        );

        payload.put(
                "product_name",
                order.getProductName()
        );

        payload.put(
                "plan_name",
                order.getVariantName()
        );

        payload.put(
                "amount",
                order.getTotalPrice()
                        .setScale(
                                2,
                                RoundingMode.UNNECESSARY
                        )
                        .toPlainString()
        );

        payload.put("currency", "RUB");

        payload.put(
                "customer_email",
                order.getEmail()
        );

        payload.put(
                "payment_status",
                mapPaymentStatus(order.getStatus())
        );

        payload.put(
                "created_at",
                order.getCreatedAt()
                        .atZone(orderTimeZone)
                        .toOffsetDateTime()
                        .toString()
        );

        payload.put(
                "paid_at",
                order.getPaidAt() == null
                        ? null
                        : order.getPaidAt().toString()
        );

        if (order.getStatus() == OrderStatus.COMPLETED
                && order.getPaidAt() == null) {

            throw new IllegalStateException(
                    "У оплаченного заказа отсутствует paidAt"
            );
        }

        return jsonMapper.writeValueAsBytes(payload);
    }

    // ==========================================
    // СТАТУСЫ REMAR -> CRM
    // ==========================================

    private String mapPaymentStatus(OrderStatus status) {

        return switch (status) {

            case PENDING_PAYMENT -> "pending";

            case COMPLETED -> "paid";

            case CANCELLED -> "cancelled";
        };
    }

    // ==========================================
    // HMAC-SHA256
    // ==========================================

    public static String sign(
            byte[] body,
            String secret
    ) {

        try {

            Mac mac = Mac.getInstance("HmacSHA256");

            mac.init(
                    new SecretKeySpec(
                            secret.getBytes(StandardCharsets.UTF_8),
                            "HmacSHA256"
                    )
            );

            byte[] signature = mac.doFinal(body);

            return "sha256="
                    + HexFormat.of().formatHex(signature);

        } catch (Exception exception) {

            throw new IllegalStateException(
                    "Ошибка формирования CRM-подписи",
                    exception
            );
        }
    }

    // ==========================================
    // ОТПРАВКА В CRM
    // ==========================================



    public CrmResponse send(byte[] body) throws Exception {

        // Реальная отправка по-прежнему требует HTTPS
        validateConfiguration();

        String encodedAccountId = URLEncoder.encode(
                accountId,
                StandardCharsets.UTF_8
        );

        URI uri = URI.create(
                webhookUrl + "?account_id=" + encodedAccountId
        );

        return sendTo(uri, body);
    }

    // Package-private: используется также локальными тестами
    CrmResponse sendTo(URI uri, byte[] body)
            throws Exception {

        boolean https = "https".equalsIgnoreCase(
                uri.getScheme()
        );

        boolean localTest = "http".equalsIgnoreCase(
                uri.getScheme()
        ) && "127.0.0.1".equals(uri.getHost());

        if (!https && !localTest) {
            throw new IllegalArgumentException(
                    "Разрешён только HTTPS или локальный тест"
            );
        }

        String signature = sign(
                body,
                webhookSecret
        );

        HttpRequest request =
                HttpRequest.newBuilder(uri)
                        .timeout(Duration.ofSeconds(10))
                        .header(
                                "Content-Type",
                                "application/json; charset=utf-8"
                        )
                        .header(
                                "X-Remar-Signature",
                                signature
                        )
                        .header(
                                "X-Request-Id",
                                UUID.randomUUID().toString()
                        )
                        .header(
                                "User-Agent",
                                "REMAR/1.0"
                        )
                        .POST(
                                HttpRequest.BodyPublishers
                                        .ofByteArray(body)
                        )
                        .build();

        HttpResponse<String> response =
                httpClient.send(
                        request,
                        HttpResponse.BodyHandlers.ofString(
                                StandardCharsets.UTF_8
                        )
                );

        return new CrmResponse(
                response.statusCode(),
                response.headers()
                        .firstValue("Retry-After")
                        .orElse(null),
                response.body()
        );
    }


    public record CrmResponse(
            int statusCode,
            String retryAfter,
            String body
    ) {

        /**
         * Удобный конструктор для случаев,
         * когда тело ответа не важно.
         */
        public CrmResponse(
                int statusCode,
                String retryAfter
        ) {
            this(statusCode, retryAfter, null);
        }
    }


    // ==========================================
    // ПРОВЕРКА НАСТРОЕК
    // ==========================================

    private void validateConfiguration() {

        if (!enabled) {
            throw new IllegalStateException(
                    "CRM-интеграция отключена"
            );
        }

        if (accountId.isBlank()
                || webhookSecret.isBlank()) {

            throw new IllegalStateException(
                    "Не настроены реквизиты CRM"
            );
        }

        try {
            UUID.fromString(accountId);
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException(
                    "Некорректный CRM_ACCOUNT_ID",
                    exception
            );
        }

        URI uri = URI.create(webhookUrl);

        if (!"https".equalsIgnoreCase(uri.getScheme())
                || uri.getHost() == null
                || uri.getRawQuery() != null
                || uri.getFragment() != null) {

            throw new IllegalStateException(
                    "Некорректный CRM webhook URL"
            );
        }
    }
}
