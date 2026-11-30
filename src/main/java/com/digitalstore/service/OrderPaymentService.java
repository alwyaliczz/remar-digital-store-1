
package com.digitalstore.service;

import com.digitalstore.entity.Order;
import com.digitalstore.enums.OrderStatus;
import com.digitalstore.repository.OrderRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Service
public class OrderPaymentService {

    private final OrderRepository orderRepository;
    private final CrmOutboxService crmOutboxService;

    public OrderPaymentService(
            OrderRepository orderRepository,
            CrmOutboxService crmOutboxService
    ) {
        this.orderRepository = orderRepository;
        this.crmOutboxService = crmOutboxService;
    }

    // ==========================================
    // ПОДТВЕРЖДЕНИЕ ОПЛАТЫ PAYANYWAY
    // ==========================================

    // Вызывать только после достоверной проверки
    // уведомления PayAnyWay.

    @Transactional
    public boolean confirmVerifiedPayment(
            Long orderId,
            String operationId
    ) {

        if (operationId == null
                || operationId.isBlank()
                || operationId.length() > 128) {

            throw new IllegalArgumentException(
                    "Некорректный идентификатор операции"
            );
        }

        Order order = orderRepository
                .findByIdForPaymentUpdate(orderId)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Заказ не найден: " + orderId
                        )
                );

        // Если заказ уже оплачен, проверяем,
        // относится ли уведомление к той же операции.

        if (order.getStatus() == OrderStatus.COMPLETED) {

            if (operationId.equals(
                    order.getPayanywayOperationId()
            )) {
                return false;
            }

            throw new IllegalArgumentException(
                    "Заказ уже оплачен другой операцией"
            );
        }

        // Оплачивать разрешено только ожидающий заказ.

        if (order.getStatus() != OrderStatus.PENDING_PAYMENT) {

            throw new IllegalStateException(
                    "Недопустимый статус заказа: "
                            + order.getStatus()
            );
        }

        // Сохраняем идентификатор операции.

        order.setPayanywayOperationId(operationId);

        // Подтверждаем оплату.

        order.setStatus(OrderStatus.COMPLETED);

        order.setPaidAt(
                OffsetDateTime.now(ZoneOffset.UTC)
        );

        // Сохраняем изменения в PostgreSQL.

        orderRepository.saveAndFlush(order);

        // Обновляем задание CRM в той же транзакции.

        crmOutboxService.enqueue(order.getId());

        return true;
    }

    // ==========================================
    // СОВМЕСТИМОСТЬ СО СТАРЫМИ ВЫЗОВАМИ
    // ==========================================

    // Временный метод для существующих тестов.
    // Не использовать для обработки PayAnyWay.
    // После обновления тестов его можно удалить.

    @Deprecated
    @Transactional
    public boolean confirmVerifiedPayment(Long orderId) {

        Order order = orderRepository
                .findByIdForPaymentUpdate(orderId)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Заказ не найден: " + orderId
                        )
                );

        if (order.getStatus() == OrderStatus.COMPLETED) {
            return false;
        }

        if (order.getStatus() != OrderStatus.PENDING_PAYMENT) {
            throw new IllegalStateException(
                    "Недопустимый статус заказа: "
                            + order.getStatus()
            );
        }

        order.setStatus(OrderStatus.COMPLETED);

        order.setPaidAt(
                OffsetDateTime.now(ZoneOffset.UTC)
        );

        orderRepository.saveAndFlush(order);

        crmOutboxService.enqueue(order.getId());

        return true;
    }
}
