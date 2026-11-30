
package com.digitalstore.service;

import com.digitalstore.entity.Order;
import com.digitalstore.repository.OrderRepository;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Map;

@Service
public class PayAnyWayNotificationService {

    private final PayAnyWaySignatureService signatureService;
    private final OrderPaymentService paymentService;
    private final OrderRepository orderRepository;

    private final boolean enabled;
    private final String merchantId;
    private final String testMode;

    public PayAnyWayNotificationService(
            PayAnyWaySignatureService signatureService,
            OrderPaymentService paymentService,
            OrderRepository orderRepository,

            @Value("${payanyway.enabled:false}")
            boolean enabled,

            @Value("${payanyway.merchant-id:}")
            String merchantId,

            @Value("${payanyway.test-mode:1}")
            String testMode
    ) {
        this.signatureService = signatureService;
        this.paymentService = paymentService;
        this.orderRepository = orderRepository;

        this.enabled = enabled;
        this.merchantId = merchantId;
        this.testMode = testMode;
    }

    // ==========================================
    // ОБРАБОТКА УВЕДОМЛЕНИЯ ОБ ОПЛАТЕ
    // ==========================================

    public boolean processPayNotification(
            Map<String, String> params
    ) {

        if (!enabled) {
            throw new IllegalStateException(
                    "PayAnyWay отключён"
            );
        }

        // 1. Проверка подлинности уведомления

        if (!signatureService.verifyPaySignature(params)) {
            throw new IllegalArgumentException(
                    "Недействительная подпись PayAnyWay"
            );
        }

        // 2. Проверка бизнес-счёта

        if (merchantId == null
                || merchantId.isBlank()
                || !merchantId.equals(params.get("MNT_ID"))) {

            throw new IllegalArgumentException(
                    "Неверный бизнес-счёт PayAnyWay"
            );
        }

        // 3. Проверка режима оплаты

        if (!testMode.equals(params.get("MNT_TEST_MODE"))) {
            throw new IllegalArgumentException(
                    "Несоответствие режима PayAnyWay"
            );
        }

        // 4. Проверка валюты

        if (!"RUB".equals(params.get("MNT_CURRENCY_CODE"))) {
            throw new IllegalArgumentException(
                    "Неверная валюта платежа"
            );
        }

        // 5. Поиск заказа

        String orderNumber =
                params.get("MNT_TRANSACTION_ID");

        Order order = orderRepository
                .findByOrderNumber(orderNumber)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Заказ не найден"
                        )
                );

        // 6. Проверка суммы

        BigDecimal receivedAmount;

        try {
            String amount = params.get("MNT_AMOUNT");

            if (amount == null
                    || !amount.matches(
                    "[0-9]+\\.[0-9]{2}"
            )) {
                throw new NumberFormatException();
            }

            receivedAmount = new BigDecimal(amount);

        } catch (NumberFormatException exception) {

            throw new IllegalArgumentException(
                    "Некорректная сумма платежа",
                    exception
            );
        }

        if (order.getTotalPrice() == null
                || receivedAmount.compareTo(
                order.getTotalPrice()
        ) != 0) {

            throw new IllegalArgumentException(
                    "Сумма платежа не совпадает с заказом"
            );
        }

        // 7. Проверка покупателя

        String subscriberId =
                params.get("MNT_SUBSCRIBER_ID");

        if (order.getEmail() == null
                || !order.getEmail().equals(subscriberId)) {

            throw new IllegalArgumentException(
                    "Покупатель не совпадает с заказом"
            );
        }

        // 8. Проверка идентификатора операции

        String operationId =
                params.get("MNT_OPERATION_ID");

        if (operationId == null
                || operationId.isBlank()) {

            throw new IllegalArgumentException(
                    "Отсутствует идентификатор операции"
            );
        }

        // 9. Подтверждение оплаты
        //
        // OrderPaymentService самостоятельно:
        // - блокирует заказ;
        // - проверяет его статус;
        // - записывает paidAt;
        // - обновляет crm_outbox;
        // - предотвращает повторную обработку.

        return paymentService.confirmVerifiedPayment(
                order.getId(),
                operationId
        );
    }
}
