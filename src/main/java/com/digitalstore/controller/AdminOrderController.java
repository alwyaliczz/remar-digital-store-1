
package com.digitalstore.controller;

import com.digitalstore.entity.Order;
import com.digitalstore.enums.OrderStatus;
import com.digitalstore.service.AdminOrderService;

import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@Controller
@RequestMapping("/admin/orders")
public class AdminOrderController {

    private final AdminOrderService adminOrderService;

    public AdminOrderController(
            AdminOrderService adminOrderService
    ) {
        this.adminOrderService = adminOrderService;
    }

    // ==========================================
    // СПИСОК ЗАКАЗОВ
    // ==========================================

    @GetMapping
    public String orderList(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            Model model
    ) {

        OrderStatus orderStatus = null;

        // Преобразуем строку в статус заказа
        if (status != null && !status.isBlank()) {
            try {
                orderStatus = OrderStatus.valueOf(status);
            } catch (IllegalArgumentException exception) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Некорректный статус заказа"
                );
            }
        }

        // Получаем заказы
        Page<Order> orders = adminOrderService.getOrders(
                search,
                orderStatus,
                page
        );

        // Передаём данные в Thymeleaf
        model.addAttribute("orders", orders);

        model.addAttribute(
                "search",
                search == null ? "" : search
        );

        model.addAttribute(
                "selectedStatus",
                status == null ? "" : status
        );

        model.addAttribute(
                "statuses",
                OrderStatus.values()
        );

        model.addAttribute(
                "currentPage",
                orders.getNumber()
        );

        model.addAttribute(
                "totalPages",
                orders.getTotalPages()
        );

        model.addAttribute(
                "totalOrders",
                orders.getTotalElements()
        );

        return "admin/orders";
    }

    // ==========================================
    // ПОДРОБНАЯ ИНФОРМАЦИЯ О ЗАКАЗЕ
    // ==========================================

    @GetMapping("/{id}")
    public String orderDetails(
            @PathVariable Long id,
            Model model
    ) {

        Order order = adminOrderService.getOrder(id);

        model.addAttribute("order", order);

        return "admin/order-details";
    }
}
