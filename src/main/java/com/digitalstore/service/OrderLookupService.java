
package com.digitalstore.service;

import com.digitalstore.entity.Order;
import com.digitalstore.repository.OrderRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Optional;

@Service
public class OrderLookupService {

    private final OrderRepository orderRepository;

    public OrderLookupService(OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    @Transactional(readOnly = true)
    public Optional<Order> findOrder(
            String orderNumber,
            String email
    ) {
        if (orderNumber == null || email == null) {
            return Optional.empty();
        }

        String normalizedNumber =
                orderNumber.trim().toUpperCase(Locale.ROOT);

        String normalizedEmail =
                email.trim().toLowerCase(Locale.ROOT);

        if (normalizedNumber.isBlank()
                || normalizedEmail.isBlank()
                || normalizedNumber.length() > 40
                || normalizedEmail.length() > 255) {
            return Optional.empty();
        }

        return orderRepository.findForCustomerCheck(
                normalizedNumber,
                normalizedEmail
        );
    }
}
