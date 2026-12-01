
package com.digitalstore.service;

import com.digitalstore.entity.Order;
import com.digitalstore.repository.OrderRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Service
@ConditionalOnProperty(
        prefix = "crm",
        name = "enabled",
        havingValue = "true"
)
public class CrmOutboxProcessor {

    private static final Logger log =
            LoggerFactory.getLogger(
                    CrmOutboxProcessor.class
            );

    // Задержки между повторными попытками
    private static final long[] RETRY_MINUTES = {
            1, 5, 30, 120, 360, 1440
    };

    // Ограничение на длину тела ответа CRM
    // в логах и в поле last_error.
    private static final int MAX_ERROR_BODY_LENGTH = 300;

    private static final RowMapper<OutboxJob> OUTBOX_ROW_MAPPER =
            (rs, rowNum) -> new OutboxJob(
                    rs.getLong("id"),
                    rs.getLong("order_id"),
                    rs.getInt("attempts")
            );

    private final JdbcTemplate jdbcTemplate;
    private final OrderRepository orderRepository;
    private final CrmWebhookClient crmClient;

    public CrmOutboxProcessor(
            JdbcTemplate jdbcTemplate,
            OrderRepository orderRepository,
            CrmWebhookClient crmClient
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.orderRepository = orderRepository;
        this.crmClient = crmClient;
    }

    // ==========================================
    // АВТОМАТИЧЕСКАЯ ОБРАБОТКА
    // ==========================================

    @Scheduled(
            fixedDelayString =
                    "${crm.poll-delay-ms:1000}"
    )
    @Transactional
    public void processNext() {

        // Блокируем одно доступное задание.
        // Другие обработчики не смогут
        // одновременно отправить этот же заказ.

        List<OutboxJob> jobs = jdbcTemplate.query("""
                SELECT
                    id,
                    order_id,
                    attempts
                FROM crm_outbox
                WHERE state IN ('PENDING', 'RETRY')
                  AND next_attempt_at <= CURRENT_TIMESTAMP
                ORDER BY next_attempt_at, id
                LIMIT 1
                FOR UPDATE SKIP LOCKED
                """,
                OUTBOX_ROW_MAPPER
        );

        if (!jobs.isEmpty()) {
            process(jobs.get(0));
        }
    }

    // ==========================================
    // НЕМЕДЛЕННАЯ ОТПРАВКА КОНКРЕТНОГО ЗАКАЗА
    // ==========================================

    /**
     * Пытается отправить заказ сразу, не дожидаясь
     * следующего запуска планировщика. Используется
     * после создания заказа, чтобы CRM получила
     * pending до редиректа покупателя.
     *
     * При сетевой ошибке задание остаётся в очереди
     * и будет повторено по обычному расписанию.
     *
     * @return true, если задание было взято в обработку
     */
    @Transactional
    public boolean processOrder(Long orderId) {

        if (orderId == null) {
            return false;
        }

        List<OutboxJob> jobs = jdbcTemplate.query("""
                SELECT
                    id,
                    order_id,
                    attempts
                FROM crm_outbox
                WHERE order_id = ?
                  AND state IN ('PENDING', 'RETRY')
                  AND next_attempt_at <= CURRENT_TIMESTAMP
                FOR UPDATE SKIP LOCKED
                """,
                OUTBOX_ROW_MAPPER,
                orderId
        );

        if (jobs.isEmpty()) {
            return false;
        }

        process(jobs.get(0));
        return true;
    }

    // ==========================================
    // АЛЕРТ О ЗАВИСШЕЙ ОЧЕРЕДИ
    // ==========================================

    @Scheduled(
            fixedDelayString =
                    "${crm.alert-check-delay-ms:3600000}",
            initialDelayString =
                    "${crm.alert-check-initial-delay-ms:60000}"
    )
    public void alertIfQueueIsStale() {

        Integer staleJobs = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM crm_outbox
                WHERE state IN ('PENDING', 'RETRY')
                  AND created_at <
                      CURRENT_TIMESTAMP - INTERVAL '24 hours'
                """,
                Integer.class
        );

        if (staleJobs != null && staleJobs > 0) {

            log.error(
                    "CRM: очередь отправки не пуста более 24 часов, jobs={}",
                    staleJobs
            );
        }

        // Задания в DEAD не ретраятся и требуют
        // ручного вмешательства администратора.
        // Сообщаем только о свежих, чтобы не
        // повторять алерт по старым записям.

        Integer deadJobs = jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM crm_outbox
                WHERE state = 'DEAD'
                  AND updated_at >
                      CURRENT_TIMESTAMP - INTERVAL '24 hours'
                """,
                Integer.class
        );

        if (deadJobs != null && deadJobs > 0) {

            log.error(
                    "CRM: есть задания, требующие вмешательства "
                            + "(DEAD) за последние 24 часа, jobs={}",
                    deadJobs
            );
        }
    }

    private void process(OutboxJob job) {

        int attempt = job.attempts() + 1;

        Order order = orderRepository
                .findByIdWithDetails(job.orderId())
                .orElse(null);

        if (order == null) {
            markDead(
                    job.id(),
                    attempt,
                    null,
                    "Заказ не найден"
            );
            return;
        }

        byte[] body;

        try {
            body = crmClient.buildPayload(order);
        } catch (Exception exception) {

            log.error(
                    "CRM: ошибка формирования JSON, orderId={}",
                    job.orderId(),
                    exception
            );

            markDead(
                    job.id(),
                    attempt,
                    null,
                    "Ошибка формирования JSON"
            );
            return;
        }

        try {

            CrmWebhookClient.CrmResponse response =
                    crmClient.send(body);

            int statusCode = response.statusCode();

            if (statusCode == 200
                    || statusCode == 202) {

                markSent(job.id(), attempt, statusCode);

                log.info(
                        "CRM: заказ отправлен, orderId={}, HTTP={}",
                        job.orderId(),
                        statusCode
                );

            } else if (statusCode == 429) {

                scheduleRetry(
                        job.id(),
                        attempt,
                        statusCode,
                        "CRM ограничила частоту запросов",
                        response.retryAfter()
                );

            } else if (statusCode >= 500
                    && statusCode <= 599) {

                scheduleRetry(
                        job.id(),
                        attempt,
                        statusCode,
                        "Временная ошибка CRM",
                        null
                );

            } else {

                // 400, 401, 409, 413
                // и другие неожиданные ответы.
                // Повторять бессмысленно — нужно
                // исправить данные или настройки.

                String detail =
                        describeResponse(response);

                markDead(
                        job.id(),
                        attempt,
                        statusCode,
                        "CRM отклонила запрос (" + statusCode + "): "
                                + detail
                );

                log.error(
                        "CRM: отклонён заказ {}, HTTP={}, ответ={}",
                        job.orderId(),
                        statusCode,
                        detail
                );
            }

        } catch (InterruptedException exception) {

            Thread.currentThread().interrupt();

            scheduleRetry(
                    job.id(),
                    attempt,
                    null,
                    "Отправка прервана",
                    null
            );

        } catch (IllegalArgumentException
                 | IllegalStateException exception) {

            // Ошибка URL, отсутствующий секрет или
            // неверный account_id не исчезнут при повторе.
            // Такое задание сразу уходит в DEAD.

            log.error(
                    "CRM: ошибка конфигурации, orderId={}",
                    job.orderId(),
                    exception
            );

            markDead(
                    job.id(),
                    attempt,
                    null,
                    "Ошибка конфигурации CRM"
            );

        } catch (Exception exception) {

            log.warn(
                    "CRM: временная ошибка отправки, orderId={}",
                    job.orderId(),
                    exception
            );

            scheduleRetry(
                    job.id(),
                    attempt,
                    null,
                    "Сетевая ошибка отправки",
                    null
            );
        }
    }

    // ==========================================
    // УСПЕШНАЯ ОТПРАВКА
    // ==========================================


    private void markSent(
            Long jobId,
            int attempt,
            int statusCode
    ) {

        jdbcTemplate.update("""
            UPDATE crm_outbox
            SET
                state = 'SENT',
                attempts = ?,
                last_http_status = ?,
                last_error = NULL,
                last_attempt_at = CURRENT_TIMESTAMP,
                sent_at = CURRENT_TIMESTAMP,
                updated_at = CURRENT_TIMESTAMP
            WHERE id = ?
            """,
                attempt,
                statusCode,
                jobId
        );
    }


    // ==========================================
    // ПОВТОРНАЯ ОТПРАВКА
    // ==========================================

    private void scheduleRetry(
            Long jobId,
            int attempt,
            Integer httpStatus,
            String error,
            String retryAfter
    ) {

        if (attempt > RETRY_MINUTES.length) {

            markDead(
                    jobId,
                    attempt,
                    httpStatus,
                    "Исчерпаны попытки: " + error
            );
            return;
        }

        long delaySeconds =
                RETRY_MINUTES[attempt - 1] * 60;

        if (httpStatus != null
                && httpStatus == 429) {

            delaySeconds = parseRetryAfter(
                    retryAfter,
                    delaySeconds
            );
        }

        jdbcTemplate.update("""
                UPDATE crm_outbox
                SET
                    state = 'RETRY',
                    attempts = ?,
                    last_http_status = ?,
                    last_error = ?,
                    last_attempt_at = CURRENT_TIMESTAMP,
                    next_attempt_at =
                        CURRENT_TIMESTAMP
                        + (? * INTERVAL '1 second'),
                    updated_at = CURRENT_TIMESTAMP
                WHERE id = ?
                """,
                attempt,
                httpStatus,
                error,
                delaySeconds,
                jobId
        );

        log.warn(
                "CRM: повторная отправка, jobId={}, попытка={}, через {} сек.",
                jobId,
                attempt,
                delaySeconds
        );
    }

    // ==========================================
    // НЕИСПРАВИМАЯ ОШИБКА
    // ==========================================

    private void markDead(
            Long jobId,
            int attempt,
            Integer httpStatus,
            String error
    ) {

        jdbcTemplate.update("""
                UPDATE crm_outbox
                SET
                    state = 'DEAD',
                    attempts = ?,
                    last_http_status = ?,
                    last_error = ?,
                    last_attempt_at = CURRENT_TIMESTAMP,
                    updated_at = CURRENT_TIMESTAMP
                WHERE id = ?
                """,
                attempt,
                httpStatus,
                error,
                jobId
        );

        log.error(
                "CRM: задание требует вмешательства, jobId={}, причина={}",
                jobId,
                error
        );
    }

    // ==========================================
    // ОПИСАНИЕ ОТВЕТА CRM ДЛЯ ЛОГА
    // ==========================================

    private String describeResponse(
            CrmWebhookClient.CrmResponse response
    ) {

        String body = response.body();

        if (body == null || body.isBlank()) {
            return "тело ответа отсутствует";
        }

        String compact = body
                .trim()
                .replaceAll("\\s+", " ");

        if (compact.length() <= MAX_ERROR_BODY_LENGTH) {
            return compact;
        }

        return compact.substring(
                0,
                MAX_ERROR_BODY_LENGTH
        ) + "…";
    }

    // ==========================================
    // RETRY-AFTER
    // ==========================================

    private long parseRetryAfter(
            String value,
            long defaultSeconds
    ) {

        if (value == null || value.isBlank()) {
            return defaultSeconds;
        }

        try {
            return Math.max(
                    1L,
                    Long.parseLong(value.trim())
            );
        } catch (NumberFormatException ignored) {
            // Возможно, HTTP-дата
        }

        try {

            ZonedDateTime retryDate =
                    ZonedDateTime.parse(
                            value.trim(),
                            DateTimeFormatter.RFC_1123_DATE_TIME
                    );

            return Math.max(
                    1L,
                    Duration.between(
                            ZonedDateTime.now(
                                    java.time.ZoneOffset.UTC
                            ),
                            retryDate
                    ).getSeconds()
            );

        } catch (Exception ignored) {
            return defaultSeconds;
        }
    }

    private record OutboxJob(
            Long id,
            Long orderId,
            int attempts
    ) {
    }
}
