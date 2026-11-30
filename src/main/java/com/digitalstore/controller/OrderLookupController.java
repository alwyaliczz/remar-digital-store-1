
package com.digitalstore.controller;

import com.digitalstore.entity.Order;
import com.digitalstore.service.OrderLookupService;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.Optional;

@Controller
@RequestMapping("/order-check")
public class OrderLookupController {

    private final OrderLookupService orderLookupService;

    public OrderLookupController(
            OrderLookupService orderLookupService
    ) {
        this.orderLookupService = orderLookupService;
    }

    @GetMapping
    public String page() {
        return "order-check";
    }

    @PostMapping
    public String check(
            @RequestParam String orderNumber,
            @RequestParam String email,
            Model model
    ) {
        Optional<Order> result = orderLookupService.findOrder(
                orderNumber,
                email
        );

        if (result.isEmpty()) {
            model.addAttribute(
                    "errorMessage",
                    "Заказ не найден. Проверьте номер заказа и email."
            );
        } else {
            model.addAttribute("order", result.get());
        }

        return "order-check";
    }
}
