
package com.digitalstore.service;

import com.digitalstore.entity.Order;
import com.digitalstore.enums.OrderStatus;
import com.digitalstore.repository.OrderRepository;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;

@Service
public class PayAnyWayCheckService {

    private final PayAnyWaySignatureService signatureService;
    private final OrderRepository orderRepository;

    private final boolean enabled;
    private final String merchantId;
    private final String testMode;

    public PayAnyWayCheckService(
            PayAnyWaySignatureService signatureService,
            OrderRepository orderRepository,

            @Value("${payanyway.enabled:false}")
            boolean enabled,

            @Value("${payanyway.merchant-id:}")
            String merchantId,

            @Value("${payanyway.test-mode:1}")
            String testMode
    ) {
        this.signatureService = signatureService;
        this.orderRepository = orderRepository;
        this.enabled = enabled;
        this.merchantId = merchantId;
        this.testMode = testMode;
    }

    // ==========================================
    // ПРОВЕРКА ЗАКАЗА ПЕРЕД ОПЛАТОЙ
    // ==========================================

    public CheckResult check(
            Map<String, String> params
    ) {

        if (!enabled) {
            throw new IllegalStateException(
                    "PayAnyWay отключён"
            );
        }

        // Проверяем подпись запроса
        if (!signatureService.verifyCheckSignature(params)) {
            throw new IllegalArgumentException(
                    "Недействительная подпись Check URL"
            );
        }

        // Проверяем бизнес-счёт
        if (merchantId == null
                || merchantId.isBlank()
                || !merchantId.equals(params.get("MNT_ID"))) {

            throw new IllegalArgumentException(
                    "Неверный бизнес-счёт"
            );
        }

        // Проверяем тестовый режим
        if (!testMode.equals(params.get("MNT_TEST_MODE"))) {
            throw new IllegalArgumentException(
                    "Неверный режим PayAnyWay"
            );
        }

        // Проверяем валюту
        if (!"RUB".equals(params.get("MNT_CURRENCY_CODE"))) {
            throw new IllegalArgumentException(
                    "Неверная валюта"
            );
        }

        String orderNumber =
                params.get("MNT_TRANSACTION_ID");

        // Ищем заказ
        Order order = orderRepository
                .findByOrderNumber(orderNumber)
                .orElse(null);

        if (order == null) {
            return new CheckResult("500", null, null);
        }

        if (order.getStatus() == OrderStatus.CANCELLED) {
            return new CheckResult("500", null, order);
        }

        BigDecimal total = order.getTotalPrice();

        if (total == null || total.signum() <= 0) {
            return new CheckResult("500", null, order);
        }

        String amount;

        try {
            amount = total.setScale(
                    2,
                    RoundingMode.UNNECESSARY
            ).toPlainString();
        } catch (ArithmeticException exception) {
            return new CheckResult("500", null, order);
        }

        // Проверяем покупателя, если идентификатор
        // передан в проверочном запросе
        String subscriber =
                params.get("MNT_SUBSCRIBER_ID");

        if (subscriber != null
                && !subscriber.isBlank()
                && !subscriber.equals(order.getEmail())) {

            return new CheckResult("500", null, order);
        }

        // Если заказ оплачен
        if (order.getStatus() == OrderStatus.COMPLETED) {
            return new CheckResult("200", amount, order);
        }

        // Проверяем полученную сумму
        String requestedAmount = params.get("MNT_AMOUNT");

        if (requestedAmount == null
                || requestedAmount.isBlank()) {

            return new CheckResult("100", amount, order);
        }

        if (!requestedAmount.matches("[0-9]+\\.[0-9]{2}")) {
            return new CheckResult("500", null, order);
        }

        BigDecimal receivedAmount =
                new BigDecimal(requestedAmount);

        if (receivedAmount.compareTo(total) != 0) {
            return new CheckResult("500", null, order);
        }

        // Заказ готов к оплате
        return new CheckResult("402", amount, order);
    }

    public record CheckResult(
            String resultCode,
            String amount,
            Order order
    ) {
    }
}
