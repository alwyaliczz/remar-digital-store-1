
package com.digitalstore.service;

import com.digitalstore.entity.Order;
import com.digitalstore.enums.OrderStatus;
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
class PayAnyWayCheckServiceTest {

    @Mock
    private PayAnyWaySignatureService signatureService;

    @Mock
    private OrderRepository orderRepository;

    private PayAnyWayCheckService service;
    private Order order;
    private Map<String, String> params;

    @BeforeEach
    void setUp() {

        service = new PayAnyWayCheckService(
                signatureService,
                orderRepository,
                true,
                "12345678",
                "1"
        );

        order = new Order();
        order.setOrderNumber("DS-TEST123");
        order.setEmail("test@example.com");
        order.setTotalPrice(new BigDecimal("990.00"));
        order.setStatus(OrderStatus.PENDING_PAYMENT);

        params = new HashMap<>();
        params.put("MNT_COMMAND", "CHECK");
        params.put("MNT_ID", "12345678");
        params.put("MNT_TRANSACTION_ID", "DS-TEST123");
        params.put("MNT_AMOUNT", "990.00");
        params.put("MNT_CURRENCY_CODE", "RUB");
        params.put("MNT_SUBSCRIBER_ID", "test@example.com");
        params.put("MNT_TEST_MODE", "1");
        params.put("MNT_SIGNATURE", "test-signature");
    }

    private void validRequest() {
        when(signatureService.verifyCheckSignature(params))
                .thenReturn(true);
    }

    private void existingOrder() {
        when(orderRepository.findByOrderNumber("DS-TEST123"))
                .thenReturn(Optional.of(order));
    }

    @Test
    void pendingOrderReturns402() {

        validRequest();
        existingOrder();

        var result = service.check(params);

        assertThat(result.resultCode()).isEqualTo("402");
        assertThat(result.amount()).isEqualTo("990.00");
    }

    @Test
    void completedOrderReturns200() {

        order.setStatus(OrderStatus.COMPLETED);
        validRequest();
        existingOrder();

        assertThat(service.check(params).resultCode())
                .isEqualTo("200");
    }

    @Test
    void cancelledOrderReturns500() {

        order.setStatus(OrderStatus.CANCELLED);
        validRequest();
        existingOrder();

        assertThat(service.check(params).resultCode())
                .isEqualTo("500");
    }

    @Test
    void unknownOrderReturns500() {

        validRequest();

        assertThat(service.check(params).resultCode())
                .isEqualTo("500");
    }

    @Test
    void incorrectAmountReturns500() {

        params.put("MNT_AMOUNT", "100.00");
        validRequest();
        existingOrder();

        assertThat(service.check(params).resultCode())
                .isEqualTo("500");
    }

    @Test
    void missingAmountReturns100() {

        params.remove("MNT_AMOUNT");
        validRequest();
        existingOrder();

        var result = service.check(params);

        assertThat(result.resultCode()).isEqualTo("100");
        assertThat(result.amount()).isEqualTo("990.00");
    }

    @Test
    void invalidSignatureIsRejected() {

        assertThatThrownBy(() -> service.check(params))
                .isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(orderRepository);
    }
}
