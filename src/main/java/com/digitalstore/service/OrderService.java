
package com.digitalstore.service;

import com.digitalstore.entity.Order;
import com.digitalstore.entity.ProductVariant;
import com.digitalstore.repository.OrderRepository;
import com.digitalstore.repository.ProductVariantRepository;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class OrderService {

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile(
                    "^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$"
            );

    // PayAnyWay принимает email покупателя в чеке
    // длиной не более 64 символов.
    private static final int MAX_RECEIPT_EMAIL_LENGTH = 64;

    private final OrderRepository orderRepository;
    private final ProductVariantRepository variantRepository;
    private final OrderCreationService orderCreationService;

    public OrderService(
            OrderRepository orderRepository,
            ProductVariantRepository variantRepository,
            OrderCreationService orderCreationService
    ) {
        this.orderRepository = orderRepository;
        this.variantRepository = variantRepository;
        this.orderCreationService = orderCreationService;
    }


    @Transactional(readOnly = true)
    public ProductVariant getAvailableVariant(Long variantId) {

        ProductVariant variant = variantRepository
                .findByIdWithProduct(variantId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Тариф не найден"
                ));

        // Товар должен быть опубликован.
        // Конкретный тариф должен быть активен.
        // Product.active больше не влияет на продажи.

        if (!Boolean.TRUE.equals(variant.getProduct().getPublished())
                || !Boolean.TRUE.equals(variant.getActive())) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Товар или тариф недоступен"
            );
        }

        return variant;
    }


    public Order createOrder(
            Long variantId,
            String email,
            UUID idempotencyKey
    ) {

        if (idempotencyKey == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Отсутствует ключ оформления заказа"
            );
        }

        // Нормализуем и проверяем email
        if (email == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Укажите корректный email"
            );
        }

        String normalizedEmail =
                email.trim().toLowerCase(Locale.ROOT);

        if (normalizedEmail.isBlank()
                || normalizedEmail.length() > MAX_RECEIPT_EMAIL_LENGTH
                || !EMAIL_PATTERN.matcher(normalizedEmail).matches()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Укажите корректный email"
            );
        }

        // Сначала ищем существующий заказ
        Order existingOrder = orderRepository
                .findByIdempotencyKey(idempotencyKey)
                .orElse(null);

        if (existingOrder != null) {
            validateRepeatedRequest(
                    existingOrder,
                    variantId,
                    normalizedEmail
            );
            return existingOrder;
        }

        ProductVariant variant = getAvailableVariant(variantId);

        try {
            return orderCreationService.insertOrder(
                    variant,
                    normalizedEmail,
                    idempotencyKey
            );

        } catch (DataIntegrityViolationException exception) {

            // Возможен одновременный запрос с тем же ключом
            Order order = orderRepository
                    .findByIdempotencyKey(idempotencyKey)
                    .orElse(null);

            if (order == null) {
                throw exception;
            }

            validateRepeatedRequest(
                    order,
                    variantId,
                    normalizedEmail
            );

            return order;
        }
    }

    private void validateRepeatedRequest(
            Order order,
            Long variantId,
            String email
    ) {

        if (!order.getProductVariant().getId().equals(variantId)
                || !order.getEmail().equals(email)) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Ключ оформления уже использован для другого заказа"
            );
        }
    }

    @Transactional(readOnly = true)
    public Order getOrderByNumber(String orderNumber) {

        return orderRepository.findByOrderNumber(orderNumber)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Заказ не найден"
                ));
    }
}
