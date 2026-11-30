
package com.digitalstore.controller;

import com.digitalstore.entity.Order;
import com.digitalstore.enums.OrderStatus;
import com.digitalstore.repository.OrderRepository;
import com.digitalstore.service.PayAnyWayPaymentService;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.servlet.view.RedirectView;

import java.util.Locale;

@Controller
@RequestMapping("/order-check")
public class OrderCheckPaymentController {

    private final OrderRepository orderRepository;
    private final PayAnyWayPaymentService paymentService;
    private final boolean paymentEnabled;

    public OrderCheckPaymentController(
            OrderRepository orderRepository,
            PayAnyWayPaymentService paymentService,
            @Value("${payanyway.enabled:false}")
            boolean paymentEnabled
    ) {
        this.orderRepository = orderRepository;
        this.paymentService = paymentService;
        this.paymentEnabled = paymentEnabled;
    }

    // ==========================================
    // ПОВТОРНАЯ ОПЛАТА СУЩЕСТВУЮЩЕГО ЗАКАЗА
    // ==========================================

    @PostMapping("/pay")
    public RedirectView payExistingOrder(
            @RequestParam String orderNumber,
            @RequestParam String email,
            RedirectAttributes redirectAttributes
    ) {

        if (!paymentEnabled) {
            return errorRedirect(
                    redirectAttributes,
                    "Оплата временно недоступна."
            );
        }

        // Проверяем входные данные.

        if (orderNumber == null || email == null
                || orderNumber.isBlank()
                || email.isBlank()
                || orderNumber.length() > 40
                || email.length() > 255) {

            return errorRedirect(
                    redirectAttributes,
                    "Не удалось подтвердить данные заказа."
            );
        }

        String normalizedNumber = orderNumber.trim();

        String normalizedEmail = email.trim()
                .toLowerCase(Locale.ROOT);

        // Повторно проверяем номер заказа и email.
        // Используем существующий запрос репозитория.

        Order order = orderRepository
                .findForCustomerCheck(
                        normalizedNumber,
                        normalizedEmail
                )
                .orElse(null);

        if (order == null) {
            return errorRedirect(
                    redirectAttributes,
                    "Не удалось подтвердить данные заказа."
            );
        }

        // Оплачивать разрешено только ожидающий заказ.

        if (order.getStatus() != OrderStatus.PENDING_PAYMENT) {
            return errorRedirect(
                    redirectAttributes,
                    "Этот заказ недоступен для оплаты."
            );
        }

        // Используем уже существующий сервис PayAnyWay.
        // Новый заказ не создаётся.

        String paymentUrl;

        try {
            paymentUrl =
                    paymentService.createPaymentUrl(order);
        } catch (IllegalStateException exception) {

            return errorRedirect(
                    redirectAttributes,
                    "Сейчас не удалось начать оплату."
            );
        }

        // Перенаправление на платёжную страницу.
        // Не добавляем параметры модели в URL.

        RedirectView redirectView =
                new RedirectView(paymentUrl);

        redirectView.setExposeModelAttributes(false);

        return redirectView;
    }

    // ==========================================
    // БЕЗОПАСНОЕ ВОЗВРАЩЕНИЕ НА ПРОВЕРКУ
    // ==========================================

    private RedirectView errorRedirect(
            RedirectAttributes attributes,
            String message
    ) {

        attributes.addFlashAttribute(
                "errorMessage",
                message
        );

        RedirectView redirectView =
                new RedirectView("/order-check", true);

        redirectView.setExposeModelAttributes(false);

        return redirectView;
    }
}
