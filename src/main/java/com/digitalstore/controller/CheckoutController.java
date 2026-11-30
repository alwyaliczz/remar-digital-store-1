
package com.digitalstore.controller;

import com.digitalstore.entity.Order;
import com.digitalstore.entity.ProductVariant;
import com.digitalstore.service.OrderService;
import com.digitalstore.service.PayAnyWayPaymentService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.view.RedirectView;

import java.util.UUID;

@Controller
@RequestMapping("/checkout")
public class CheckoutController {

    private static final String SESSION_ORDER_KEY =
            "checkoutOrderNumber";

    private final OrderService orderService;
    private final PayAnyWayPaymentService paymentService;

    public CheckoutController(
            OrderService orderService,
            PayAnyWayPaymentService paymentService
    ) {
        this.orderService = orderService;
        this.paymentService = paymentService;
    }

    // ==========================================
    // СТРАНИЦА ОФОРМЛЕНИЯ
    // ==========================================

    @GetMapping
    public String checkoutPage(
            @RequestParam Long variantId,
            Model model
    ) {

        ProductVariant variant =
                orderService.getAvailableVariant(variantId);

        model.addAttribute("variant", variant);

        model.addAttribute(
                "idempotencyKey",
                UUID.randomUUID()
        );

        return "checkout";
    }

    // ==========================================
    // СОЗДАНИЕ ЗАКАЗА
    // ==========================================

    @PostMapping
    public String createOrder(
            @RequestParam Long variantId,
            @RequestParam String email,
            @RequestParam UUID idempotencyKey,
            HttpSession session
    ) {

        Order order = orderService.createOrder(
                variantId,
                email,
                idempotencyKey
        );

        session.setAttribute(
                SESSION_ORDER_KEY,
                order.getOrderNumber()
        );

        return "redirect:/checkout/order";
    }

    // ==========================================
    // СТРАНИЦА СОЗДАННОГО ЗАКАЗА
    // ==========================================

    @GetMapping("/order")
    public String orderPage(
            HttpServletRequest request,
            HttpServletResponse response,
            Model model
    ) {

        response.setHeader(
                "Cache-Control",
                "no-store, no-cache, must-revalidate"
        );

        response.setHeader(
                "Pragma",
                "no-cache"
        );

        response.setHeader(
                "Referrer-Policy",
                "no-referrer"
        );

        HttpSession session =
                request.getSession(false);

        if (session == null) {
            return "redirect:/order-check";
        }

        Object orderNumber =
                session.getAttribute(SESSION_ORDER_KEY);

        if (!(orderNumber instanceof String number)
                || number.isBlank()) {

            return "redirect:/order-check";
        }

        Order order =
                orderService.getOrderByNumber(number);

        model.addAttribute("order", order);

        return "order";
    }

    // ==========================================
    // ПЕРЕХОД НА ОПЛАТУ PAYANYWAY
    // ==========================================

    @PostMapping("/pay")
    public RedirectView payOrder(
            HttpServletRequest request
    ) {

        HttpSession session =
                request.getSession(false);

        if (session == null) {
            return new RedirectView("/order-check", true);
        }

        Object orderNumber =
                session.getAttribute(SESSION_ORDER_KEY);

        if (!(orderNumber instanceof String number)
                || number.isBlank()) {

            return new RedirectView("/order-check", true);
        }

        // Получаем заказ из базы данных.

        Order order =
                orderService.getOrderByNumber(number);

        // Сервис проверяет статус заказа,
        // сумму и конфигурацию PayAnyWay,
        // затем формирует подписанный URL.

        String paymentUrl =
                paymentService.createPaymentUrl(order);

        // Перенаправляем покупателя на PayAnyWay.
        // В параметры перенаправления не добавляем
        // данные модели Spring MVC.

        RedirectView redirectView =
                new RedirectView(paymentUrl);

        redirectView.setExposeModelAttributes(false);

        return redirectView;
    }
}
