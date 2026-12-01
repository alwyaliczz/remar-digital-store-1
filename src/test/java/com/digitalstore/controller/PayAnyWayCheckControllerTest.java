
package com.digitalstore.controller;

import com.digitalstore.entity.Order;
import com.digitalstore.service.PayAnyWayCheckService;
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

class PayAnyWayCheckControllerTest {

    private MockMvc mockMvc;

    private PayAnyWayCheckService checkService;
    private PayAnyWaySignatureService signatureService;

    private Order order;

    private static final String URL =
            "/api/payanyway/check";

    @BeforeEach
    void setUp() {

        checkService = mock(PayAnyWayCheckService.class);

        signatureService =
                new PayAnyWaySignatureService("QWERTY");

        // Фискальные параметры используются
        // только для тестирования формата JSON.
        // Это не production-настройки REMAR.

        PayAnyWayCheckController controller =
                new PayAnyWayCheckController(
                        checkService,
                        signatureService,
                        "none",
                        "service",
                        "full_prepayment"
                );

        mockMvc = MockMvcBuilders
                .standaloneSetup(controller)
                .build();

        order = new Order();

        order.setOrderNumber("DS-TEST123");
        order.setEmail("test@example.com");
        order.setTotalPrice(new BigDecimal("990.00"));
        order.setProductName("Тестовый товар");
        order.setVariantName("1 месяц");
    }

    // ==========================================
    // ЗАКАЗ ГОТОВ К ОПЛАТЕ
    // ==========================================

    @Test
    void pendingOrderReturns402WithReceipt()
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
                        .param("MNT_ID", "54600817")
                        .param(
                                "MNT_TRANSACTION_ID",
                                "DS-TEST123"
                        )
                )
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(
                        "application/json"
                ))
                .andExpect(jsonPath("$.resultCode")
                        .value("402"))
                .andExpect(jsonPath("$.amount")
                        .value("990.00"))
                .andExpect(jsonPath("$.receipt.client.email")
                        .value("test@example.com"))
                .andExpect(jsonPath("$.receipt.items[0].name")
                        .value("Тестовый товар - 1 месяц"))
                .andExpect(jsonPath("$.receipt.items[0].price")
                        .value("990.00"))
                .andExpect(jsonPath("$.receipt.items[0].quantity")
                        .value(1))
                .andExpect(jsonPath("$.receipt.items[0].vat")
                        .value("none"))
                .andExpect(jsonPath("$.receipt.items[0].paymentObject")
                        .value("service"))
                .andExpect(jsonPath("$.receipt.items[0].paymentMethod")
                        .value("full_prepayment"));
    }

    // ==========================================
    // ПОДПИСЬ ОТВЕТА
    // ==========================================

    @Test
    void responseHasCorrectSignature()
            throws Exception {

        when(checkService.check(anyMap()))
                .thenReturn(
                        new PayAnyWayCheckService.CheckResult(
                                "402",
                                "990.00",
                                order
                        )
                );

        String expectedSignature =
                signatureService.generateResponseSignature(
                        "402",
                        "54600817",
                        "DS-TEST123"
                );

        mockMvc.perform(post(URL)
                        .param("MNT_ID", "54600817")
                        .param(
                                "MNT_TRANSACTION_ID",
                                "DS-TEST123"
                        )
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.signature")
                        .value(expectedSignature));
    }

    // ==========================================
    // ЗАПРОС СУММЫ
    // ==========================================

    @Test
    void missingAmountReturns100()
            throws Exception {

        when(checkService.check(anyMap()))
                .thenReturn(
                        new PayAnyWayCheckService.CheckResult(
                                "100",
                                "990.00",
                                order
                        )
                );

        mockMvc.perform(post(URL)
                        .param("MNT_ID", "54600817")
                        .param(
                                "MNT_TRANSACTION_ID",
                                "DS-TEST123"
                        )
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultCode")
                        .value("100"))
                .andExpect(jsonPath("$.amount")
                        .value("990.00"))
                .andExpect(jsonPath("$.receipt.items[0].price")
                        .value("990.00"));
    }

    // ==========================================
    // ЗАКАЗ УЖЕ ОПЛАЧЕН
    // ==========================================

    @Test
    void completedOrderReturns200()
            throws Exception {

        when(checkService.check(anyMap()))
                .thenReturn(
                        new PayAnyWayCheckService.CheckResult(
                                "200",
                                "990.00",
                                order
                        )
                );

        mockMvc.perform(post(URL)
                        .param("MNT_ID", "54600817")
                        .param(
                                "MNT_TRANSACTION_ID",
                                "DS-TEST123"
                        )
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultCode")
                        .value("200"))
                .andExpect(jsonPath("$.receipt.client.email")
                        .value("test@example.com"))
                .andExpect(jsonPath("$.receipt.items[0].name")
                        .value("Тестовый товар - 1 месяц"));
    }

    // ==========================================
    // НЕДЕЙСТВИТЕЛЬНЫЙ ЗАКАЗ
    // ==========================================

    @Test
    void invalidOrderReturns500()
            throws Exception {

        when(checkService.check(anyMap()))
                .thenReturn(
                        new PayAnyWayCheckService.CheckResult(
                                "500",
                                null,
                                null
                        )
                );

        mockMvc.perform(post(URL)
                        .param("MNT_ID", "54600817")
                        .param(
                                "MNT_TRANSACTION_ID",
                                "UNKNOWN"
                        )
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultCode")
                        .value("500"))
                .andExpect(jsonPath("$.receipt")
                        .doesNotExist());
    }

    // ==========================================
    // НЕКОРРЕКТНЫЙ ЗАПРОС
    // ==========================================

    @Test
    void invalidSignatureIsRejected()
            throws Exception {

        when(checkService.check(anyMap()))
                .thenThrow(
                        new IllegalArgumentException(
                                "Недействительная подпись"
                        )
                );

        mockMvc.perform(post(URL)
                        .param("MNT_ID", "54600817")
                        .param(
                                "MNT_TRANSACTION_ID",
                                "DS-TEST123"
                        )
                )
                .andExpect(status().isBadRequest());
    }

    // ==========================================
    // ДУБЛИРУЮЩИЕСЯ ПАРАМЕТРЫ
    // ==========================================

    @Test
    void duplicateParametersAreRejected()
            throws Exception {

        mockMvc.perform(post(URL)
                        .param(
                                "MNT_AMOUNT",
                                "990.00",
                                "100.00"
                        )
                )
                .andExpect(status().isBadRequest());

        verifyNoInteractions(checkService);
    }

    // ==========================================
    // ОТСУТСТВУЮТ ФИСКАЛЬНЫЕ НАСТРОЙКИ
    // ==========================================

    @Test
    void completedOrderWithoutReceiptConfigurationStillReturns200()
            throws Exception {

        PayAnyWayCheckController unconfigured =
                new PayAnyWayCheckController(
                        checkService,
                        signatureService,
                        "",
                        "",
                        ""
                );

        MockMvc unconfiguredMvc =
                MockMvcBuilders
                        .standaloneSetup(unconfigured)
                        .build();

        when(checkService.check(anyMap()))
                .thenReturn(
                        new PayAnyWayCheckService.CheckResult(
                                "200",
                                "990.00",
                                order
                        )
                );

        unconfiguredMvc.perform(post(URL)
                        .param("MNT_ID", "54600817")
                        .param(
                                "MNT_TRANSACTION_ID",
                                "DS-TEST123"
                        )
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultCode")
                        .value("200"))
                .andExpect(jsonPath("$.receipt")
                        .doesNotExist());
    }

    @Test
    void missingReceiptConfigurationReturns503()
            throws Exception {

        PayAnyWayCheckController unconfigured =
                new PayAnyWayCheckController(
                        checkService,
                        signatureService,
                        "",
                        "",
                        ""
                );

        MockMvc unconfiguredMvc =
                MockMvcBuilders
                        .standaloneSetup(unconfigured)
                        .build();

        when(checkService.check(anyMap()))
                .thenReturn(
                        new PayAnyWayCheckService.CheckResult(
                                "402",
                                "990.00",
                                order
                        )
                );

        unconfiguredMvc.perform(post(URL)
                        .param("MNT_ID", "54600817")
                        .param(
                                "MNT_TRANSACTION_ID",
                                "DS-TEST123"
                        )
                )
                .andExpect(
                        status().isServiceUnavailable()
                );
    }
}
