
package com.digitalstore.service;

import com.digitalstore.entity.Order;
import com.digitalstore.repository.OrderRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PayAnyWayNotificationServiceTest {

    @Mock
    private PayAnyWaySignatureService signatureService;

    @Mock
    private OrderPaymentService paymentService;

    @Mock
    private OrderRepository orderRepository;

    private PayAnyWayNotificationService service;
    private Order order;
    private Map<String, String> params;

    @BeforeEach
    void setUp() {

        service = new PayAnyWayNotificationService(
                signatureService,
                paymentService,
                orderRepository,
                true,
                "12345678",
                "1"
        );

        order = new Order();
        order.setId(42L);
        order.setOrderNumber("DS-TEST123");
        order.setEmail("test@example.com");
        order.setTotalPrice(
                new BigDecimal("990.00")
        );

        params = new HashMap<>();

        params.put("MNT_ID", "12345678");
        params.put("MNT_TRANSACTION_ID", "DS-TEST123");
        params.put("MNT_OPERATION_ID", "OP-12345");
        params.put("MNT_AMOUNT", "990.00");
        params.put("MNT_CURRENCY_CODE", "RUB");
        params.put("MNT_SUBSCRIBER_ID", "test@example.com");
        params.put("MNT_TEST_MODE", "1");
        params.put("MNT_SIGNATURE", "test-signature");
    }

    private void validSignature() {
        when(signatureService.verifyPaySignature(params))
                .thenReturn(true);
    }

    private void existingOrder() {
        when(orderRepository.findByOrderNumber("DS-TEST123"))
                .thenReturn(Optional.of(order));
    }

    // ==========================================
    // УСПЕШНАЯ ОПЛАТА
    // ==========================================

    @Test
    void validPaymentIsConfirmed() {

        validSignature();
        existingOrder();

        when(paymentService.confirmVerifiedPayment(
                42L,
                "OP-12345"
        )).thenReturn(true);

        boolean result =
                service.processPayNotification(params);

        assertThat(result).isTrue();

        verify(paymentService, times(1))
                .confirmVerifiedPayment(
                        42L,
                        "OP-12345"
                );
    }

    // ==========================================
    // НЕДЕЙСТВИТЕЛЬНАЯ ПОДПИСЬ
    // ==========================================

    @Test
    void invalidSignatureIsRejected() {

        assertThatThrownBy(() ->
                service.processPayNotification(params)
        ).isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(paymentService);
    }

    // ==========================================
    // НЕВЕРНАЯ СУММА
    // ==========================================

    @Test
    void incorrectAmountIsRejected() {

        params.put("MNT_AMOUNT", "100.00");

        validSignature();
        existingOrder();

        assertThatThrownBy(() ->
                service.processPayNotification(params)
        ).isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(paymentService);
    }

    // ==========================================
    // НЕВЕРНЫЙ БИЗНЕС-СЧЁТ
    // ==========================================

    @Test
    void incorrectMerchantIsRejected() {

        params.put("MNT_ID", "99999999");

        validSignature();

        assertThatThrownBy(() ->
                service.processPayNotification(params)
        ).isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(paymentService);
    }

    // ==========================================
    // НЕВЕРНЫЙ ТЕСТОВЫЙ РЕЖИМ
    // ==========================================

    @Test
    void incorrectTestModeIsRejected() {

        params.put("MNT_TEST_MODE", "0");

        validSignature();

        assertThatThrownBy(() ->
                service.processPayNotification(params)
        ).isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(paymentService);
    }

    // ==========================================
    // НЕВЕРНАЯ ВАЛЮТА
    // ==========================================

    @Test
    void incorrectCurrencyIsRejected() {

        params.put("MNT_CURRENCY_CODE", "USD");

        validSignature();

        assertThatThrownBy(() ->
                service.processPayNotification(params)
        ).isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(paymentService);
    }

    // ==========================================
    // НЕВЕРНЫЙ ПОКУПАТЕЛЬ
    // ==========================================

    @Test
    void incorrectSubscriberIsRejected() {

        params.put(
                "MNT_SUBSCRIBER_ID",
                "another@example.com"
        );

        validSignature();
        existingOrder();

        assertThatThrownBy(() ->
                service.processPayNotification(params)
        ).isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(paymentService);
    }

    // ==========================================
    // ПОВТОРНОЕ УВЕДОМЛЕНИЕ
    // ==========================================

    @Test
    void repeatedPaymentIsNotProcessedAgain() {

        validSignature();
        existingOrder();

        when(paymentService.confirmVerifiedPayment(
                42L,
                "OP-12345"
        )).thenReturn(false);

        boolean result =
                service.processPayNotification(params);

        assertThat(result).isFalse();

        verify(paymentService, times(1))
                .confirmVerifiedPayment(
                        42L,
                        "OP-12345"
                );
    }
}
