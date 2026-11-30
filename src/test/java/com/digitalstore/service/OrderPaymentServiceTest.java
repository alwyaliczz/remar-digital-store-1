
package com.digitalstore.service;

import com.digitalstore.entity.Order;
import com.digitalstore.enums.OrderStatus;
import com.digitalstore.repository.OrderRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderPaymentServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private CrmOutboxService crmOutboxService;

    @InjectMocks
    private OrderPaymentService paymentService;

    private Order order;

    @BeforeEach
    void setUp() {

        order = new Order();
        order.setId(42L);
        order.setStatus(OrderStatus.PENDING_PAYMENT);
    }

    @Test
    void confirmsPaymentAndEnqueuesCrmUpdate() {

        when(orderRepository.findByIdForPaymentUpdate(42L))
                .thenReturn(Optional.of(order));

        boolean result =
                paymentService.confirmVerifiedPayment(42L);

        assertThat(result).isTrue();

        assertThat(order.getStatus())
                .isEqualTo(OrderStatus.COMPLETED);

        assertThat(order.getPaidAt())
                .isNotNull();

        verify(orderRepository)
                .saveAndFlush(order);

        verify(crmOutboxService)
                .enqueue(42L);
    }

    @Test
    void repeatedConfirmationDoesNotEnqueueAgain() {

        order.setStatus(OrderStatus.COMPLETED);

        when(orderRepository.findByIdForPaymentUpdate(42L))
                .thenReturn(Optional.of(order));

        boolean result =
                paymentService.confirmVerifiedPayment(42L);

        assertThat(result).isFalse();

        verify(orderRepository, never())
                .saveAndFlush(any(Order.class));

        verifyNoInteractions(crmOutboxService);
    }

    @Test
    void cancelledOrderCannotBeConfirmed() {

        order.setStatus(OrderStatus.CANCELLED);

        when(orderRepository.findByIdForPaymentUpdate(42L))
                .thenReturn(Optional.of(order));

        assertThatThrownBy(() ->
                paymentService.confirmVerifiedPayment(42L)
        ).isInstanceOf(IllegalStateException.class);

        verify(orderRepository, never())
                .saveAndFlush(any(Order.class));

        verifyNoInteractions(crmOutboxService);
    }
}
