
package com.digitalstore.controller;

import com.digitalstore.dto.ContactLinks;
import com.digitalstore.entity.Order;
import com.digitalstore.entity.ProductVariant;
import com.digitalstore.enums.OrderStatus;
import com.digitalstore.service.ContactLinkService;
import com.digitalstore.service.CrmOutboxProcessor;
import com.digitalstore.service.OrderService;
import com.digitalstore.service.PayAnyWayPaymentService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.view.RedirectView;

import java.util.UUID;

@Controller
@RequestMapping("/checkout")
public class CheckoutController {

    private static final Logger log =
            LoggerFactory.getLogger(
                    CheckoutController.class
            );

    private static final String SESSION_ORDER_KEY =
            "checkoutOrderNumber";

    private final OrderService orderService;
    private final PayAnyWayPaymentService paymentService;
    private final ContactLinkService contactLinkService;
    private final ObjectProvider<CrmOutboxProcessor>
            crmOutboxProcessorProvider;

    public CheckoutController(
            OrderService orderService,
            PayAnyWayPaymentService paymentService,
            ContactLinkService contactLinkService,
            ObjectProvider<CrmOutboxProcessor>
                    crmOutboxProcessorProvider
    ) {
        this.orderService = orderService;
        this.paymentService = paymentService;
        this.contactLinkService = contactLinkService;
        this.crmOutboxProcessorProvider =
                crmOutboxProcessorProvider;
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

        // Пытаемся отправить заказ в CRM сразу,
        // до перехода покупателя на страницу заказа.
        // При недоступности CRM заказ уже лежит
        // в crm_outbox и будет повторён планировщиком.

        sendOrderToCrm(order);

        return "redirect:/checkout/order";
    }

    private void sendOrderToCrm(Order order) {

        CrmOutboxProcessor processor =
                crmOutboxProcessorProvider.getIfAvailable();

        if (processor == null) {
            return;
        }

        try {

            processor.processOrder(order.getId());

        } catch (RuntimeException exception) {

            // Ошибка отправки не должна ломать оформление.
            // Задание остаётся в очереди.

            log.warn(
                    "CRM: не удалось отправить заказ сразу, orderId={}",
                    order.getId(),
                    exception
            );
        }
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

        addContactLinks(model, order);

        return "order";
    }

    /**
     * Кнопки Telegram и MAX показываем только после оплаты.
     * Ссылки на рабочие аккаунты компании задаются в админке.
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
