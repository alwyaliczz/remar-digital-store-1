
package com.digitalstore.service;

import com.digitalstore.entity.Order;
import com.digitalstore.repository.OrderRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.ArgumentMatchers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.nio.charset.StandardCharsets;
import java.sql.ResultSet;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CrmOutboxProcessorTest {

    @Mock
    private JdbcTemplate jdbcTemplate;

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private CrmWebhookClient crmClient;

    @InjectMocks
    private CrmOutboxProcessor processor;

    private Order order;

    private final byte[] payload =
            "{\"order_number\":\"TEST-001\"}"
                    .getBytes(StandardCharsets.UTF_8);

    @BeforeEach
    void setUp() throws Exception {

        order = new Order();
        order.setId(42L);

        // Имитируем одну запись из crm_outbox
        lenient().doAnswer(invocation -> {

            RowMapper<?> mapper =
                    invocation.getArgument(1);

            ResultSet rs = mock(ResultSet.class);

            when(rs.getLong("id")).thenReturn(7L);
            when(rs.getLong("order_id")).thenReturn(42L);
            when(rs.getInt("attempts")).thenReturn(0);

            return List.of(mapper.mapRow(rs, 0));

        }).when(jdbcTemplate).query(
                anyString(),
                ArgumentMatchers.<RowMapper<Object>>any()
        );

        // Тот же результат для запроса конкретного заказа:
        // processOrder использует перегрузку query с параметром.
        lenient().doAnswer(invocation -> {

            RowMapper<?> mapper =
                    invocation.getArgument(1);

            ResultSet rs = mock(ResultSet.class);

            when(rs.getLong("id")).thenReturn(7L);
            when(rs.getLong("order_id")).thenReturn(42L);
            when(rs.getInt("attempts")).thenReturn(0);

            return List.of(mapper.mapRow(rs, 0));

        }).when(jdbcTemplate).query(
                anyString(),
                ArgumentMatchers.<RowMapper<Object>>any(),
                any(Object[].class)
        );

        when(orderRepository.findByIdWithDetails(42L))
                .thenReturn(Optional.of(order));

        when(crmClient.buildPayload(order))
                .thenReturn(payload);
    }

    // ==========================================
    // УСПЕШНАЯ ОТПРАВКА
    // ==========================================

    @Test
    void http202MarksJobAsSent() throws Exception {

        when(crmClient.send(payload))
                .thenReturn(
                        new CrmWebhookClient.CrmResponse(
                                202, null
                        )
                );

        processor.processNext();

        assertUpdateState("SENT");
        verify(crmClient).send(payload);
    }

    @Test
    void http200MarksJobAsSent() throws Exception {

        when(crmClient.send(payload))
                .thenReturn(
                        new CrmWebhookClient.CrmResponse(
                                200, null
                        )
                );

        processor.processNext();

        assertUpdateState("SENT");
    }

    @Test
    void processOrderSendsRequestedOrderImmediately()
            throws Exception {

        when(crmClient.send(payload))
                .thenReturn(
                        new CrmWebhookClient.CrmResponse(
                                202, null
                        )
                );

        assertThat(processor.processOrder(42L)).isTrue();

        assertUpdateState("SENT");
        verify(orderRepository)
                .findByIdWithDetails(42L);
    }

    // ==========================================
    // ВРЕМЕННЫЕ ОШИБКИ
    // ==========================================

    @Test
    void http500SchedulesRetry() throws Exception {

        when(crmClient.send(payload))
                .thenReturn(
                        new CrmWebhookClient.CrmResponse(
                                500, null
                        )
                );

        processor.processNext();

        assertUpdateState("RETRY");
    }

    @Test
    void http429UsesRetryAfter() throws Exception {

        when(crmClient.send(payload))
                .thenReturn(
                        new CrmWebhookClient.CrmResponse(
                                429, "90"
                        )
                );

        processor.processNext();

        assertUpdateState("RETRY");

        Object[] args = getUpdateArguments();

        // SQL, attempt, HTTP, error, delay, jobId
        assertThat(args[4]).isEqualTo(90L);
    }

    @Test
    void networkErrorSchedulesRetry() throws Exception {

        when(crmClient.send(payload))
                .thenThrow(
                        new java.io.IOException(
                                "Connection refused"
                        )
                );

        processor.processNext();

        assertUpdateState("RETRY");
    }

    // ==========================================
    // НЕИСПРАВИМАЯ ОШИБКА
    // ==========================================

    @Test
    void http401MarksJobAsDead() throws Exception {

        when(crmClient.send(payload))
                .thenReturn(
                        new CrmWebhookClient.CrmResponse(
                                401, null
                        )
                );

        processor.processNext();

        assertUpdateState("DEAD");
    }

    @Test
    void configurationErrorMarksJobAsDead() throws Exception {

        when(crmClient.send(payload))
                .thenThrow(
                        new IllegalStateException(
                                "Не настроены реквизиты CRM"
                        )
                );

        processor.processNext();

        assertUpdateState("DEAD");
    }

    @Test
    void http400MarksJobAsDeadAndStoresCrmError()
            throws Exception {

        when(crmClient.send(payload))
                .thenReturn(
                        new CrmWebhookClient.CrmResponse(
                                400,
                                null,
                                "{\"error\":{\"code\":\"validation_error\","
                                        + "\"message\":\"amount\"}}"
                        )
                );

        processor.processNext();

        assertUpdateState("DEAD");

        Object[] args = getUpdateArguments();

        // SQL, attempt, HTTP, error, jobId
        assertThat((String) args[3])
                .contains("validation_error");
    }

    // ==========================================
    // ПРОВЕРКА SQL-ОБНОВЛЕНИЯ
    // ==========================================

    private void assertUpdateState(String state) {

        Object[] args = getUpdateArguments();

        String sql = (String) args[0];

        assertThat(sql)
                .contains("state = '" + state + "'");

        assertThat(args[1])
                .isEqualTo(1);
    }

    private Object[] getUpdateArguments() {

        var updates = mockingDetails(jdbcTemplate)
                .getInvocations()
                .stream()
                .filter(invocation ->
                        invocation.getMethod()
                                .getName()
                                .equals("update")
                )
                .toList();

        assertThat(updates).hasSize(1);

        return updates.get(0).getArguments();
    }
}
