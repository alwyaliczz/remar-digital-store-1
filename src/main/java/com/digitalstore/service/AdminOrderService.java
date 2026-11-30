
package com.digitalstore.service;

import com.digitalstore.entity.Order;
import com.digitalstore.enums.OrderStatus;
import com.digitalstore.repository.OrderRepository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Locale;

@Service
@Transactional(readOnly = true)
public class AdminOrderService {

    private static final int PAGE_SIZE = 20;

    private final OrderRepository orderRepository;

    public AdminOrderService(OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    // ==========================================
    // ПОЛУЧЕНИЕ СПИСКА ЗАКАЗОВ
    // ==========================================

    public Page<Order> getOrders(
            String search,
            OrderStatus status,
            int page
    ) {

        int safePage = Math.max(page, 0);

        Pageable pageable = PageRequest.of(
                safePage,
                PAGE_SIZE
        );

        // Поиск по номеру заказа или email
        if (search != null && !search.isBlank()) {

            String query = search.trim();

            if (query.toUpperCase(Locale.ROOT)
                    .startsWith("DS-")) {

                return orderRepository
                        .findByOrderNumberContainingIgnoreCaseOrderByCreatedAtDescIdDesc(
                                query,
                                pageable
                        );
            }

            return orderRepository
                    .findByEmailContainingIgnoreCaseOrderByCreatedAtDescIdDesc(
                            query,
                            pageable
                    );
        }

        // Фильтрация по статусу
        if (status != null) {

            return orderRepository
                    .findByStatusOrderByCreatedAtDescIdDesc(
                            status,
                            pageable
                    );
        }

        // Все заказы
        return orderRepository
                .findAllByOrderByCreatedAtDescIdDesc(pageable);
    }

    // ==========================================
    // ПОДРОБНЫЙ ПРОСМОТР ЗАКАЗА
    // ==========================================

    public Order getOrder(Long id) {

        return orderRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Заказ не найден"
                ));
    }
}
