
-- ==========================================
-- REMAR: ИНТЕГРАЦИЯ С CRM
-- ==========================================

-- Дата подтверждения оплаты.
-- Пока оплата не подтверждена, значение NULL.

ALTER TABLE orders
    ADD COLUMN paid_at TIMESTAMPTZ;


-- ==========================================
-- ОЧЕРЕДЬ ОТПРАВКИ ЗАКАЗОВ В CRM
-- ==========================================

CREATE TABLE crm_outbox (

                            id BIGSERIAL PRIMARY KEY,

    -- Связь с заказом REMAR
                            order_id BIGINT NOT NULL
                                REFERENCES orders(id),

    -- Состояние отправки
                            state VARCHAR(20) NOT NULL DEFAULT 'PENDING',

    -- Версия данных для синхронизации
                            revision BIGINT NOT NULL DEFAULT 1,

    -- Количество попыток отправки
                            attempts INTEGER NOT NULL DEFAULT 0,

    -- Следующая попытка
                            next_attempt_at TIMESTAMPTZ
                                NOT NULL DEFAULT CURRENT_TIMESTAMP,

    -- Последний HTTP-код CRM
                            last_http_status INTEGER,

    -- Последняя ошибка
                            last_error TEXT,

    -- Время последней попытки
                            last_attempt_at TIMESTAMPTZ,

    -- Время успешной отправки
                            sent_at TIMESTAMPTZ,

                            created_at TIMESTAMPTZ
                                NOT NULL DEFAULT CURRENT_TIMESTAMP,

                            updated_at TIMESTAMPTZ
                                NOT NULL DEFAULT CURRENT_TIMESTAMP,

                            CONSTRAINT ux_crm_outbox_order
                                UNIQUE (order_id),

                            CONSTRAINT chk_crm_outbox_state
                                CHECK (
                                    state IN (
                                              'PENDING',
                                              'RETRY',
                                              'SENT',
                                              'DEAD'
                                        )
                                    ),

                            CONSTRAINT chk_crm_outbox_attempts
                                CHECK (attempts >= 0)
);


-- Индекс для получения ожидающих заданий

CREATE INDEX idx_crm_outbox_pending
    ON crm_outbox (next_attempt_at, id)
    WHERE state IN ('PENDING', 'RETRY');
