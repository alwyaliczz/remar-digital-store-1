
package com.digitalstore.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CrmOutboxService {

    private final JdbcTemplate jdbcTemplate;

    public CrmOutboxService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    // ==========================================
    // ПОСТАНОВКА ЗАКАЗА В ОЧЕРЕДЬ CRM
    // ==========================================

    @Transactional(
            propagation = Propagation.MANDATORY
    )
    public void enqueue(Long orderId) {

        if (orderId == null) {
            throw new IllegalArgumentException(
                    "Не указан ID заказа"
            );
        }

        jdbcTemplate.update("""
            INSERT INTO crm_outbox (
                order_id,
                state,
                revision,
                attempts,
                next_attempt_at
            )
            VALUES (
                ?,
                'PENDING',
                1,
                0,
                CURRENT_TIMESTAMP
            )

            ON CONFLICT (order_id)
            DO UPDATE SET

                state = 'PENDING',

                revision = crm_outbox.revision + 1,

                attempts = 0,

                next_attempt_at = CURRENT_TIMESTAMP,

                last_http_status = NULL,

                last_error = NULL,

                sent_at = NULL,

                updated_at = CURRENT_TIMESTAMP
            """, orderId);
    }
}
