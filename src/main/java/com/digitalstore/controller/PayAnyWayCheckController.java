
package com.digitalstore.controller;

import com.digitalstore.entity.Order;
import com.digitalstore.service.PayAnyWayCheckService;
import com.digitalstore.service.PayAnyWaySignatureService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/payanyway")
public class PayAnyWayCheckController {

    private static final Logger log =
            LoggerFactory.getLogger(
                    PayAnyWayCheckController.class
            );

    private static final int MAX_RECEIPT_EMAIL_LENGTH = 64;

    private static final BigDecimal MAX_RECEIPT_ITEM_PRICE =
            new BigDecimal("42949672.95");

    private static final Set<String> VALID_VAT = Set.of(
            "none", "vat0", "vat5", "vat105",
            "vat7", "vat107", "vat10", "vat110",
            "vat20", "vat120", "vat22", "vat122"
    );

    private static final Set<String> VALID_METHODS = Set.of(
            "full_prepayment",
            "prepayment",
            "advance",
            "full_payment",
            "partial_payment",
            "credit",
            "credit_payment"
    );

    private static final Set<String> VALID_OBJECTS = Set.of(
            "commodity",
            "excise",
            "job",
            "service",
            "gambling_bet",
            "gambling_prize",
            "lottery",
            "lottery_prize",
            "intellectual_activity",
            "payment",
            "agent_commission",
            "composite",
            "another",
            "property_right",
            "sales_tax",
            "resort_fee"
    );

    private final PayAnyWayCheckService checkService;
    private final PayAnyWaySignatureService signatureService;

    private final String vat;
    private final String paymentObject;
    private final String paymentMethod;

    public PayAnyWayCheckController(
            PayAnyWayCheckService checkService,
            PayAnyWaySignatureService signatureService,

            @Value("${payanyway.receipt.vat:}")
            String vat,

            @Value("${payanyway.receipt.payment-object:}")
            String paymentObject,

            @Value("${payanyway.receipt.payment-method:}")
            String paymentMethod
    ) {
        this.checkService = checkService;
        this.signatureService = signatureService;
        this.vat = vat;
        this.paymentObject = paymentObject;
        this.paymentMethod = paymentMethod;
    }

    // ==========================================
    // CHECK URL
    // ==========================================

    @RequestMapping(
            value = "/check",
            method = {
                    RequestMethod.GET,
                    RequestMethod.POST
            },
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public ResponseEntity<Map<String, Object>> check(
            @RequestParam MultiValueMap<String, String> rawParams
    ) {

        Map<String, String> params = new LinkedHashMap<>();

        // Не допускаем неоднозначные параметры.

        for (var entry : rawParams.entrySet()) {

            if (entry.getValue() == null
                    || entry.getValue().size() != 1) {

                log.warn(
                        "PayAnyWay Check: дублирующийся или пустой параметр"
                );

                return ResponseEntity.badRequest().build();
            }

            params.put(
                    entry.getKey(),
                    entry.getValue().get(0)
            );
        }

        try {

            // Проверяем запрос через сервис.

            PayAnyWayCheckService.CheckResult result =
                    checkService.check(params);

            String merchantId =
                    params.get("MNT_ID");

            String transactionId =
                    params.get("MNT_TRANSACTION_ID");

            String code =
                    result.resultCode();

            // Формируем подпись ответа.

            String signature =
                    signatureService.generateResponseSignature(
                            code,
                            merchantId,
                            transactionId
                    );

            Map<String, Object> response =
                    new LinkedHashMap<>();

            response.put("id", merchantId);
            response.put("transactionId", transactionId);
            response.put("resultCode", code);
            response.put("signature", signature);

            if (result.amount() != null) {
                response.put("amount", result.amount());
            }

            response.put("externalId", transactionId);

            // Если заказ готов к оплате,
            // формируем данные для чека.

            if ("402".equals(code) || "100".equals(code)) {

                validateReceiptConfiguration();

                response.put(
                        "receipt",
                        buildReceipt(result.order())
                );

            } else if ("200".equals(code)
                    && result.order() != null
                    && isReceiptConfigurationValid()) {

                // Для уже оплаченного заказа чек не обязателен
                // для проведения платежа. Если фискальные настройки
                // корректны, возвращаем его для полноты ответа.
                try {
                    response.put(
                            "receipt",
                            buildReceipt(result.order())
                    );
                } catch (IllegalStateException
                         | ArithmeticException exception) {

                    log.warn(
                            "PayAnyWay Check: не удалось сформировать "
                                    + "чек для оплаченного заказа: {}",
                            exception.getMessage()
                    );
                }
            }

            log.info(
                    "PayAnyWay Check: проверка завершена, resultCode={}",
                    code
            );

            return ResponseEntity.ok(response);

        } catch (IllegalArgumentException exception) {

            // Подпись неверна, параметры некорректны
            // либо счёт не совпадает.

            log.warn(
                    "PayAnyWay Check: запрос отклонён: {}",
                    exception.getMessage()
            );

            return ResponseEntity.badRequest().build();

        } catch (Exception exception) {

            // Ошибки конфигурации и внутренние ошибки.
            // Логируем исключение, но не отдаём
            // подробности наружу.

            log.error(
                    "PayAnyWay Check: внутренняя ошибка",
                    exception
            );

            return ResponseEntity
                    .status(503)
                    .build();
        }
    }

    // ==========================================
    // ФОРМИРОВАНИЕ ЧЕКА
    // ==========================================

    private Map<String, Object> buildReceipt(Order order) {

        if (order == null) {
            throw new IllegalStateException(
                    "Не найдены данные заказа для чека"
            );
        }

        if (order.getEmail() == null
                || order.getEmail().isBlank()
                || order.getEmail().length() > MAX_RECEIPT_EMAIL_LENGTH
                || order.getTotalPrice() == null) {

            throw new IllegalStateException(
                    "Недостаточно данных для чека"
            );
        }

        BigDecimal price =
                order.getTotalPrice().setScale(
                        2,
                        RoundingMode.UNNECESSARY
                );

        if (price.compareTo(MAX_RECEIPT_ITEM_PRICE) > 0) {

            throw new IllegalStateException(
                    "Сумма позиции превышает лимит PayAnyWay"
            );
        }

        String productName = order.getProductName();
        String variantName = order.getVariantName();

        if (productName == null
                || productName.isBlank()
                || variantName == null
                || variantName.isBlank()) {

            throw new IllegalStateException(
                    "Отсутствует название товара или тарифа"
            );
        }

        String itemName = (
                productName + " - " + variantName
        ).replaceAll(
                "[^\\p{L}\\p{N} ._-]",
                " "
        ).replaceAll(
                "\\s+",
                " "
        ).trim();

        if (itemName.isBlank()
                || itemName.length() > 128) {

            throw new IllegalStateException(
                    "Некорректное название позиции для чека"
            );
        }

        Map<String, Object> item =
                new LinkedHashMap<>();

        item.put("name", itemName);
        item.put("price", price.toPlainString());
        item.put("quantity", 1);
        item.put("vat", vat);
        item.put("paymentObject", paymentObject);
        item.put("paymentMethod", paymentMethod);

        Map<String, Object> receipt =
                new LinkedHashMap<>();

        receipt.put(
                "client",
                Map.of("email", order.getEmail())
        );

        receipt.put(
                "items",
                List.of(item)
        );

        return receipt;
    }

    // ==========================================
    // ПРОВЕРКА НАСТРОЕК ФИСКАЛИЗАЦИИ
    // ==========================================

    private boolean isReceiptConfigurationValid() {

        return vat != null
                && paymentObject != null
                && paymentMethod != null
                && VALID_VAT.contains(vat)
                && VALID_OBJECTS.contains(paymentObject)
                && VALID_METHODS.contains(paymentMethod);
    }

    private void validateReceiptConfiguration() {

        if (vat == null || !VALID_VAT.contains(vat)) {

            throw new IllegalStateException(
                    "Некорректная ставка НДС PayAnyWay"
            );
        }

        if (paymentObject == null
                || !VALID_OBJECTS.contains(paymentObject)) {

            throw new IllegalStateException(
                    "Не настроен предмет расчёта PayAnyWay"
            );
        }

        if (paymentMethod == null
                || !VALID_METHODS.contains(paymentMethod)) {

            throw new IllegalStateException(
                    "Не настроен способ расчёта PayAnyWay"
            );
        }
    }
}
