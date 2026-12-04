
package com.digitalstore.controller;

import com.digitalstore.dto.ContactLinks;
import com.digitalstore.entity.Order;
import com.digitalstore.entity.Product;
import com.digitalstore.entity.ProductVariant;
import com.digitalstore.enums.OrderStatus;
import com.digitalstore.service.ContactLinkService;
import com.digitalstore.service.CrmOutboxProcessor;
import com.digitalstore.service.OrderService;
import com.digitalstore.service.PayAnyWayPaymentService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.spring6.view.ThymeleafViewResolver;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import java.math.BigDecimal;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * PayAnyWay возвращает покупателя на /checkout/order,
 * поэтому кнопки мессенджеров нужны и на этой странице.
 */
class CheckoutOrderMessengerButtonsTest {

    private static final String ORDER_NUMBER = "DS-539E5F1D881B";

    private MockMvc mockMvc;

    private OrderService orderService;
    private ContactLinkService contactLinkService;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {

        orderService = mock(OrderService.class);
        contactLinkService = mock(ContactLinkService.class);

        ObjectProvider<CrmOutboxProcessor> processorProvider =
                mock(ObjectProvider.class);

        CheckoutController controller = new CheckoutController(
                orderService,
                mock(PayAnyWayPaymentService.class),
                contactLinkService,
                processorProvider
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
                        new PaymentAvailabilityAdvice(true)
                )
                .setViewResolvers(viewResolver)
                .build();
    }

    @Test
    void showsMessengerButtonsOnPaidOrderPage() throws Exception {

        Order order = order(OrderStatus.COMPLETED);

        when(orderService.getOrderByNumber(ORDER_NUMBER))
                .thenReturn(order);

        when(contactLinkService.getLinks(order)).thenReturn(
                new ContactLinks(
                        "https://t.me/remar_support?text=hello",
                        "https://max.ru/remar?text=hello",
                        "Здравствуйте!"
                )
        );

        mockMvc.perform(get("/checkout/order")
                        .sessionAttr(
                                "checkoutOrderNumber",
                                ORDER_NUMBER
                        ))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "messenger-button-telegram"
                )))
                .andExpect(content().string(containsString(
                        "messenger-button-max"
                )));
    }

    @Test
    void hidesMessengerButtonsWhileOrderIsNotPaid() throws Exception {

        when(orderService.getOrderByNumber(ORDER_NUMBER))
                .thenReturn(order(OrderStatus.PENDING_PAYMENT));

        mockMvc.perform(get("/checkout/order")
                        .sessionAttr(
                                "checkoutOrderNumber",
                                ORDER_NUMBER
                        ))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString(
                        "messenger-button-telegram"
                ))))
                .andExpect(content().string(not(containsString(
                        "messenger-button-max"
                ))));

        verify(contactLinkService, never()).getLinks(
                org.mockito.ArgumentMatchers.any()
        );
    }

    // ==========================================
    // SEO: СЛУЖЕБНЫЕ СТРАНИЦЫ ЗАКРЫТЫ ОТ ИНДЕКСА
    // ==========================================

    @Test
    void checkoutPageIsHiddenFromSearchIndex() throws Exception {

        when(orderService.getAvailableVariant(15L))
                .thenReturn(variant());

        mockMvc.perform(get("/checkout").param("variantId", "15"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "noindex, nofollow"
                )))
                .andExpect(content().string(not(containsString(
                        "rel=\"canonical\""
                ))));
    }

    @Test
    void orderPageIsHiddenFromSearchIndex() throws Exception {

        when(orderService.getOrderByNumber(ORDER_NUMBER))
                .thenReturn(order(OrderStatus.PENDING_PAYMENT));

        mockMvc.perform(get("/checkout/order")
                        .sessionAttr(
                                "checkoutOrderNumber",
                                ORDER_NUMBER
                        ))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(
                        "noindex, nofollow"
                )))
                .andExpect(content().string(not(containsString(
                        "rel=\"canonical\""
                ))));
    }

    // ==========================================
    // ВСПОМОГАТЕЛЬНЫЕ МЕТОДЫ
    // ==========================================

    private static Order order(OrderStatus status) {

        Product product = new Product();

        product.setName("iMazing ключ активации");

        ProductVariant variant = new ProductVariant();

        variant.setProduct(product);
        variant.setName("test-imazing");
        variant.setPrice(new BigDecimal("10.00"));

        Order order = new Order();

        order.setOrderNumber(ORDER_NUMBER);
        order.setEmail("buyer@example.com");
        order.setProductVariant(variant);
        order.setProductName(product.getName());
        order.setVariantName(variant.getName());
        order.setTotalPrice(new BigDecimal("10.00"));
        order.setStatus(status);

        return order;
    }

    private static ProductVariant variant() {

        Product product = new Product();

        product.setName("iMazing ключ активации");
        product.setSlug("imazing");

        ProductVariant variant = new ProductVariant();

        variant.setId(15L);
        variant.setProduct(product);
        variant.setName("test-imazing");
        variant.setPrice(new BigDecimal("10.00"));

        return variant;
    }
}
