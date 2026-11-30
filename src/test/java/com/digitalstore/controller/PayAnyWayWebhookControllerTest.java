
package com.digitalstore.controller;

import com.digitalstore.service.PayAnyWayNotificationService;
import com.digitalstore.service.PayAnyWaySignatureService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.*;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class   PayAnyWayWebhookControllerTest {

    private MockMvc mockMvc;

    private PayAnyWayNotificationService notificationService;

    private PayAnyWaySignatureService signatureService;

    @BeforeEach
    void setUp() {

        notificationService =
                mock(PayAnyWayNotificationService.class);

        signatureService =
                new PayAnyWaySignatureService("QWERTY");

        PayAnyWayWebhookController controller =
                new PayAnyWayWebhookController(
                        notificationService,
                        signatureService
                );

        mockMvc = MockMvcBuilders
                .standaloneSetup(controller)
                .build();
    }

    // ==========================================
    // УСПЕШНОЕ УВЕДОМЛЕНИЕ
    // ==========================================

    @Test
    void validNotificationReturnsXml200()
            throws Exception {

        when(notificationService.processPayNotification(anyMap()))
                .thenReturn(true);

        String expectedSignature =
                signatureService.generateResponseSignature(
                        "200",
                        "54600817",
                        "DS-TEST123"
                );

        mockMvc.perform(post("/api/payanyway/pay")
                        .param("MNT_ID", "54600817")
                        .param("MNT_TRANSACTION_ID", "DS-TEST123")
                )
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(
                        "application/xml"
                ))
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString(
                                "<MNT_RESULT_CODE>200</MNT_RESULT_CODE>"
                        )
                ))
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString(
                                "<MNT_SIGNATURE>"
                                        + expectedSignature
                                        + "</MNT_SIGNATURE>"
                        )
                ));

        verify(notificationService, times(1))
                .processPayNotification(anyMap());
    }

    // ==========================================
    // ПОВТОРНОЕ УВЕДОМЛЕНИЕ
    // ==========================================

    @Test
    void repeatedNotificationIsAcknowledged()
            throws Exception {

        // false = заказ уже был оплачен

        when(notificationService.processPayNotification(anyMap()))
                .thenReturn(false);

        mockMvc.perform(post("/api/payanyway/pay")
                        .param("MNT_ID", "54600817")
                        .param("MNT_TRANSACTION_ID", "DS-TEST123")
                )
                .andExpect(status().isOk())
                .andExpect(content().string(
                        org.hamcrest.Matchers.containsString(
                                "<MNT_RESULT_CODE>200</MNT_RESULT_CODE>"
                        )
                ));
    }

    // ==========================================
    // НЕВЕРНЫЕ ДАННЫЕ
    // ==========================================

    @Test
    void invalidNotificationIsRejected()
            throws Exception {

        when(notificationService.processPayNotification(anyMap()))
                .thenThrow(
                        new IllegalArgumentException(
                                "Недействительная подпись"
                        )
                );

        mockMvc.perform(post("/api/payanyway/pay")
                        .param("MNT_ID", "54600817")
                        .param("MNT_TRANSACTION_ID", "DS-TEST123")
                )
                .andExpect(status().isBadRequest());

    }

    // ==========================================
    // ДУБЛИРУЮЩИЕСЯ ПАРАМЕТРЫ
    // ==========================================

    @Test
    void duplicateParametersAreRejected()
            throws Exception {

        mockMvc.perform(post("/api/payanyway/pay")
                        .param(
                                "MNT_AMOUNT",
                                "990.00",
                                "100.00"
                        )
                )
                .andExpect(status().isBadRequest());

        verifyNoInteractions(notificationService);
    }

    // ==========================================
    // ВРЕМЕННАЯ ОШИБКА
    // ==========================================

    @Test
    void internalFailureReturns503()
            throws Exception {

        when(notificationService.processPayNotification(anyMap()))
                .thenThrow(
                        new IllegalStateException(
                                "Database unavailable"
                        )
                );

        mockMvc.perform(post("/api/payanyway/pay")
                        .param("MNT_ID", "54600817")
                        .param("MNT_TRANSACTION_ID", "DS-TEST123")
                )
                .andExpect(
                        status().isServiceUnavailable()
                );
    }
}
