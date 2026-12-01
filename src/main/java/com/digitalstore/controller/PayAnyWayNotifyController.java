
package com.digitalstore.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Единый адрес оповещений PayAnyWay.
 *
 * PayAnyWay отправляет и проверку заказа (MNT_COMMAND=CHECK),
 * и уведомление об оплате (MNT_COMMAND=PAYMENT). Если в кабинете
 * задано одно поле «URL оповещения», оба запроса приходят
 * на один адрес — этот контроллер разводит их по обработчикам.
 *
 * Если в кабинете есть отдельные поля Check URL и Pay URL,
 * можно указывать /api/payanyway/check и /api/payanyway/pay.
 */
@RestController
@RequestMapping("/api/payanyway")
public class PayAnyWayNotifyController {

    private static final Logger log =
            LoggerFactory.getLogger(
                    PayAnyWayNotifyController.class
            );

    private final PayAnyWayCheckController checkController;
    private final PayAnyWayWebhookController webhookController;

    public PayAnyWayNotifyController(
            PayAnyWayCheckController checkController,
            PayAnyWayWebhookController webhookController
    ) {
        this.checkController = checkController;
        this.webhookController = webhookController;
    }

    // ==========================================
    // ЕДИНЫЙ URL ОПОВЕЩЕНИЙ
    // ==========================================

    @RequestMapping(
            value = "/notify",
            method = {
                    RequestMethod.GET,
                    RequestMethod.POST
            }
    )
    public ResponseEntity<?> notify(
            @RequestParam MultiValueMap<String, String> rawParams
    ) {

        String command = command(rawParams);

        if ("CHECK".equalsIgnoreCase(command)) {

            // Проверка заказа: ответ в формате JSON.

            return asJson(
                    checkController.check(rawParams)
            );
        }

        if ("PAYMENT".equalsIgnoreCase(command)) {

            // Уведомление об оплате: ответ в формате XML.

            return webhookController.handlePayment(
                    rawParams
            );
        }

        log.warn(
                "PayAnyWay Notify: неизвестная команда, MNT_COMMAND={}",
                command
        );

        return ResponseEntity.badRequest().build();
    }

    // ==========================================
    // ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ
    // ==========================================

    private static String command(
            MultiValueMap<String, String> rawParams
    ) {

        List<String> values =
                rawParams.get("MNT_COMMAND");

        // Отсутствующий или неоднозначный MNT_COMMAND
        // не позволяет выбрать обработчик.

        if (values == null || values.size() != 1) {
            return null;
        }

        return values.get(0);
    }

    private static ResponseEntity<?> asJson(
            ResponseEntity<?> response
    ) {

        Object body = response.getBody();

        if (body == null) {
            return ResponseEntity
                    .status(response.getStatusCode())
                    .contentType(MediaType.APPLICATION_JSON)
                    .build();
        }

        return ResponseEntity
                .status(response.getStatusCode())
                .contentType(MediaType.APPLICATION_JSON)
                .body(body);
    }
}
