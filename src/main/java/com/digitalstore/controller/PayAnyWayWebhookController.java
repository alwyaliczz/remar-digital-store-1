
package com.digitalstore.controller;

import com.digitalstore.service.PayAnyWayNotificationService;
import com.digitalstore.service.PayAnyWaySignatureService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/payanyway")
public class PayAnyWayWebhookController {

    private static final Logger log =
            LoggerFactory.getLogger(
                    PayAnyWayWebhookController.class
            );

    private final PayAnyWayNotificationService notificationService;
    private final PayAnyWaySignatureService signatureService;

    public PayAnyWayWebhookController(
            PayAnyWayNotificationService notificationService,
            PayAnyWaySignatureService signatureService
    ) {
        this.notificationService = notificationService;
        this.signatureService = signatureService;
    }

    // ==========================================
    // УВЕДОМЛЕНИЕ ОБ УСПЕШНОЙ ОПЛАТЕ
    // ==========================================

    @RequestMapping(
            value = "/pay",
            method = {
                    RequestMethod.POST,
                    RequestMethod.GET
            },
            produces = MediaType.APPLICATION_XML_VALUE
    )
    public ResponseEntity<String> handlePayment(
            @RequestParam MultiValueMap<String, String> rawParams
    ) {

        Map<String, String> params = new HashMap<>();

        // Отклоняем неоднозначные параметры.
        // Например, два разных MNT_AMOUNT.

        for (var entry : rawParams.entrySet()) {

            if (entry.getValue() == null
                    || entry.getValue().size() != 1) {

                return ResponseEntity
                        .badRequest()
                        .body("");
            }

            params.put(
                    entry.getKey(),
                    entry.getValue().get(0)
            );
        }

        try {

            // Проверка и подтверждение оплаты.
            // false означает, что заказ уже оплачен.
            // Это не ошибка повторного уведомления.

            notificationService.processPayNotification(params);

            String merchantId = params.get("MNT_ID");
            String transactionId =
                    params.get("MNT_TRANSACTION_ID");

            String resultCode = "200";

            String signature =
                    signatureService.generateResponseSignature(
                            resultCode,
                            merchantId,
                            transactionId
                    );

            String xml = """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <MNT_RESPONSE>
                        <MNT_ID>%s</MNT_ID>
                        <MNT_TRANSACTION_ID>%s</MNT_TRANSACTION_ID>
                        <MNT_RESULT_CODE>%s</MNT_RESULT_CODE>
                        <MNT_SIGNATURE>%s</MNT_SIGNATURE>
                    </MNT_RESPONSE>
                    """.formatted(
                    escapeXml(merchantId),
                    escapeXml(transactionId),
                    resultCode,
                    signature
            );

            log.info(
                    "PayAnyWay: уведомление обработано, order={}",
                    transactionId
            );

            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_XML)
                    .body(xml);

        } catch (IllegalArgumentException exception) {

            log.warn(
                    "PayAnyWay: уведомление отклонено: {}",
                    exception.getMessage()
            );

            return ResponseEntity
                    .badRequest()
                    .body("");

        } catch (Exception exception) {

            log.error(
                    "PayAnyWay: ошибка обработки уведомления",
                    exception
            );

            return ResponseEntity
                    .status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body("");
        }
    }

    private static String escapeXml(String value) {

        if (value == null) {
            return "";
        }

        return value
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&apos;");
    }
}
