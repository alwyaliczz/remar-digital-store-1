
package com.digitalstore.controller;

import com.digitalstore.dto.ContactLinks;
import com.digitalstore.entity.Order;
import com.digitalstore.enums.OrderStatus;
import com.digitalstore.service.ContactLinkService;
import com.digitalstore.service.OrderLookupService;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.Optional;

@Controller
@RequestMapping("/order-check")
public class OrderLookupController {

    private final OrderLookupService orderLookupService;
    private final ContactLinkService contactLinkService;

    public OrderLookupController(
            OrderLookupService orderLookupService,
            ContactLinkService contactLinkService
    ) {
        this.orderLookupService = orderLookupService;
        this.contactLinkService = contactLinkService;
    }

    @GetMapping
    public String page(
            @RequestParam(required = false) String payment,
            Model model
    ) {

        if ("failed".equals(payment)) {
            model.addAttribute(
                    "errorMessage",
                    "Оплата не была завершена. "
                            + "Проверьте статус заказа или попробуйте снова."
            );
        }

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

            Order order = result.get();

            model.addAttribute("order", order);

            addContactLinks(model, order);
        }

        return "order-check";
    }

    /**
     * Кнопки мессенджеров показываем только для оплаченного
     * заказа: до оплаты покупателю ещё не с кем связываться.
     * Ссылки приходят из настроек админки.
     */
    private void addContactLinks(
            Model model,
            Order order
    ) {

        if (order.getStatus() != OrderStatus.COMPLETED) {
            return;
        }

        ContactLinks links = contactLinkService.getLinks(order);

        model.addAttribute(
                "contactTelegramUrl",
                links.telegramUrl()
        );

        model.addAttribute(
                "contactMaxUrl",
                links.maxUrl()
        );

        model.addAttribute(
                "contactMessage",
                links.message()
        );
    }
}
