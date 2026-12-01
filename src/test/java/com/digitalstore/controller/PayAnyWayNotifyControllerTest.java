
package com.digitalstore.controller;

import com.digitalstore.entity.Order;
import com.digitalstore.service.PayAnyWayCheckService;
import com.digitalstore.service.PayAnyWayNotificationService;
import com.digitalstore.service.PayAnyWaySignatureService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;

import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.*;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class PayAnyWayNotifyControllerTest {

    private MockMvc mockMvc;

    private PayAnyWayCheckService checkService;
    private PayAnyWayNotificationService notificationService;

    private Order order;

    private static final String URL =
            "/api/payanyway/notify";

    @BeforeEach
    void setUp() {

        checkService = mock(PayAnyWayCheckService.class);
        notificationService =
                mock(PayAnyWayNotificationService.class);

        PayAnyWaySignatureService signatureService =
                new PayAnyWaySignatureService("QWERTY");

        PayAnyWayCheckController checkController =
                new PayAnyWayCheckController(
                        checkService,
                        signatureService,
                        "none",
                        "service",
                        "full_payment"
                );

        PayAnyWayWebhookController webhookController =
                new PayAnyWayWebhookController(
                        notificationService,
                        signatureService
                );

        PayAnyWayNotifyController notifyController =
                new PayAnyWayNotifyController(
                        checkController,
                        webhookController
                );

        mockMvc = MockMvcBuilders
                .standaloneSetup(notifyController)
                .build();

        order = new Order();

        order.setOrderNumber("DS-TEST123");
        order.setEmail("test@example.com");
        order.setTotalPrice(new BigDecimal("990.00"));
        order.setProductName("Тестовый товар");
        order.setVariantName("1 месяц");
    }

    // ==========================================
    // CHECK
    // ==========================================

    @Test
    void checkCommandReturns402Json()
            throws Exception {

        when(checkService.check(anyMap()))
                .thenReturn(
                        new PayAnyWayCheckService.CheckResult(
                                "402",
                                "990.00",
                                order
                        )
                );

        mockMvc.perform(post(URL)
                        .param("MNT_COMMAND", "CHECK")
                        .param("MNT_ID", "54600817")
                        .param(
                                "MNT_TRANSACTION_ID",
                                "DS-TEST123"
                        )
                        .param("MNT_AMOUNT", "990.00"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(
                        "application/json"
                ))
                .andExpect(jsonPath("$.resultCode")
                        .value("402"))
                .andExpect(jsonPath("$.receipt.items[0].vat")
                        .value("none"))
                .andExpect(jsonPath("$.receipt.items[0].paymentObject")
                        .value("service"))
                .andExpect(jsonPath("$.receipt.items[0].paymentMethod")
                        .value("full_payment"));

        verify(checkService).check(anyMap());
    }

    // ==========================================
    // PAYMENT
    // ==========================================

    @Test
    void paymentCommandReturnsXml()
            throws Exception {

        mockMvc.perform(post(URL)
                        .param("MNT_COMMAND", "PAYMENT")
                        .param("MNT_ID", "54600817")
                        .param(
                                "MNT_TRANSACTION_ID",
                                "DS-TEST123"
                        )
                        .param("MNT_AMOUNT", "990.00"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(
                        "application/xml"
                ))
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString(
                                "<MNT_RESULT_CODE>200</MNT_RESULT_CODE>"
                        )
                ));

        verify(notificationService)
                .processPayNotification(anyMap());
    }

    // ==========================================
    // НЕИЗВЕСТНАЯ КОМАНДА
    // ==========================================

    @Test
    void unknownCommandIsRejected()
            throws Exception {

        mockMvc.perform(post(URL)
                        .param("MNT_COMMAND", "REFUND")
                        .param("MNT_ID", "54600817")
                        .param(
                                "MNT_TRANSACTION_ID",
                                "DS-TEST123"
                        ))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(
                checkService,
                notificationService
        );
    }

    @Test
    void missingCommandIsRejected()
            throws Exception {

        mockMvc.perform(post(URL)
                        .param("MNT_ID", "54600817")
                        .param(
                                "MNT_TRANSACTION_ID",
                                "DS-TEST123"
                        ))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(
                checkService,
                notificationService
        );
    }
}

