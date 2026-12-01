package com.digitalstore.service;

import com.digitalstore.repository.OrderRepository;
import com.digitalstore.repository.ProductVariantRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private ProductVariantRepository variantRepository;

    @Mock
    private OrderCreationService orderCreationService;

    private OrderService service;

    @BeforeEach
    void setUp() {

        service = new OrderService(
                orderRepository,
                variantRepository,
                orderCreationService
        );
    }

    @Test
    void rejectsEmailLongerThanPayAnyWayReceiptLimit() {

        String email = "a".repeat(60) + "@example.com";

        assertThatThrownBy(() ->
                service.createOrder(
                        1L,
                        email,
                        UUID.randomUUID()
                )
        )
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(exception -> assertThat(
                        ((ResponseStatusException) exception)
                                .getStatusCode()
                ).isEqualTo(HttpStatus.BAD_REQUEST));

        verifyNoInteractions(
                orderRepository,
                variantRepository,
                orderCreationService
        );
    }
}
