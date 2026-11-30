
package com.digitalstore.service;

import com.digitalstore.entity.Order;
import com.digitalstore.entity.ProductVariant;
import com.digitalstore.enums.OrderStatus;
import com.digitalstore.repository.OrderRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.UUID;

@Service
public class OrderCreationService {
    private final CrmOutboxService crmOutboxService;
    private final OrderRepository orderRepository;

    public OrderCreationService(
            OrderRepository orderRepository,
            CrmOutboxService crmOutboxService
    ) {
        this.orderRepository = orderRepository;
        this.crmOutboxService = crmOutboxService;
    }

    @Transactional
    public Order insertOrder(
            ProductVariant variant,
            String email,
            UUID idempotencyKey
    ) {

        Order order = new Order();

        order.setOrderNumber(
                "DS-" + UUID.randomUUID()
                        .toString()
                        .replace("-", "")
                        .substring(0, 12)
                        .toUpperCase(Locale.ROOT)
        );

        order.setEmail(email);
        order.setProductVariant(variant);

// Фиксируем данные покупки
        order.setTotalPrice(variant.getPrice());
        order.setProductName(variant.getProduct().getName());
        order.setVariantName(variant.getName());

        order.setStatus(OrderStatus.PENDING_PAYMENT);
        order.setIdempotencyKey(idempotencyKey);

        // Сохраняем заказ
        Order savedOrder = orderRepository.saveAndFlush(order);

// В той же транзакции ставим его в очередь CRM
        crmOutboxService.enqueue(savedOrder.getId());

        return savedOrder;
    }
}
