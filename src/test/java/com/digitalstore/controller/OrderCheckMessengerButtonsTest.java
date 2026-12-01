
package com.digitalstore.controller;

import com.digitalstore.dto.ContactLinks;
import com.digitalstore.entity.Order;
import com.digitalstore.entity.Product;
import com.digitalstore.entity.ProductVariant;
import com.digitalstore.enums.OrderStatus;
import com.digitalstore.service.ContactLinkService;
import com.digitalstore.service.OrderLookupService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.view.ThymeleafViewResolver;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.math.BigDecimal;
import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Кнопки Telegram и MAX должны появляться на странице
 * проверки заказа только после оплаты.
 */
class OrderCheckMessengerButtonsTest {

    private static final String TELEGRAM_URL =
            "https://t.me/remar_support?text=hello";

    private static final String MAX_URL =
            "https://max.ru/remar?text=hello";

    private static final String MESSAGE =
            "Здравствуйте!";

    private MockMvc mockMvc;

    private OrderLookupService orderLookupService;
    private ContactLinkService contactLinkService;

    @BeforeEach
    void setUp() {

        orderLookupService = mock(OrderLookupService.class);
        contactLinkService = mock(ContactLinkService.class);

        OrderLookupController controller = new OrderLookupController(
                orderLookupService,
                contactLinkService
        );

        ClassLoaderTemplateResolver resolver =
                new ClassLoaderTemplateResolver();

        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setCharacterEncoding("UTF-8");
        resolver.setCacheable(false);

        SpringTemplateEngine engine = new SpringTemplateEngine();

        engine.setTemplateResolver(resolver);

        ThymeleafViewResolver viewResolver =
                new ThymeleafViewResolver();

        viewResolver.setTemplateEngine(engine);
        viewResolver.setCharacterEncoding("UTF-8");

        mockMvc = MockMvcBuilders
                .standaloneSetup(controller)
                .setControllerAdvice(
                        new PaymentAvailabilityAdvice(false)
                )
                .setViewResolvers(viewResolver)
                .build();
    }

    @Test
    void showsMessengerButtonsForPaidOrder() throws Exception {

        Order order = order(OrderStatus.COMPLETED);

        when(orderLookupService.findOrder(any(), any()))
                .thenReturn(Optional.of(order));

        when(contactLinkService.getLinks(order)).thenReturn(
                new ContactLinks(
                        TELEGRAM_URL,
                        MAX_URL,
                        MESSAGE
                )
        );

        mockMvc.perform(post("/order-check")
                        .param("orderNumber", "DS-539E5F1D881B")
                        .param("email", "buyer@example.com"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "messenger-button-telegram"
                )))
                .andExpect(content().string(containsString(
                        TELEGRAM_URL
                )))
                .andExpect(content().string(containsString(
                        "messenger-button-max"
                )))
                .andExpect(content().string(containsString(
                        MAX_URL
                )))
                .andExpect(content().string(containsString(
                        "data-copy-message=\"Здравствуйте!\""
                )))
                .andExpect(content().string(containsString(
                        "Скопировать сообщение"
                )));
    }

    @Test
    void hidesMessengerButtonsForUnpaidOrder() throws Exception {

        when(orderLookupService.findOrder(any(), any()))
                .thenReturn(Optional.of(order(
                        OrderStatus.PENDING_PAYMENT
                )));

        mockMvc.perform(post("/order-check")
                        .param("orderNumber", "DS-539E5F1D881B")
                        .param("email", "buyer@example.com"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "Ожидает оплаты"
                )))
                .andExpect(content().string(not(containsString(
                        "messenger-button-telegram"
                ))))
                .andExpect(content().string(not(containsString(
                        "messenger-button-max"
                ))));

        verify(contactLinkService, never()).getLinks(any());
    }

    @Test
    void showsNothingWhenOrderIsNotFound() throws Exception {

        when(orderLookupService.findOrder(any(), any()))
                .thenReturn(Optional.empty());

        mockMvc.perform(post("/order-check")
                        .param("orderNumber", "DS-000000000000")
                        .param("email", "buyer@example.com"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "Заказ не найден"
                )))
                .andExpect(content().string(not(containsString(
                        "messenger-button-telegram"
                ))));

        verify(contactLinkService, never()).getLinks(any());
    }

    // ==========================================
    // ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ
    // ==========================================

    private static Order order(OrderStatus status) {

        Product product = new Product();

        product.setName("iMazing ключ активации");

        ProductVariant variant = new ProductVariant();

        variant.setProduct(product);
        variant.setName("1 устройство 1 год");
        variant.setPrice(new BigDecimal("10.00"));

        Order order = new Order();

        order.setOrderNumber("DS-539E5F1D881B");
        order.setEmail("buyer@example.com");
        order.setProductVariant(variant);
        order.setProductName(product.getName());
        order.setVariantName(variant.getName());
        order.setTotalPrice(new BigDecimal("10.00"));
        order.setStatus(status);

        return order;
    }
}

