
CREATE TABLE orders (
                        id BIGSERIAL PRIMARY KEY,

                        order_number VARCHAR(40) NOT NULL UNIQUE,

                        email VARCHAR(255) NOT NULL,

                        product_variant_id BIGINT NOT NULL
                            REFERENCES product_variants(id),

                        total_price NUMERIC(12, 2) NOT NULL
                            CHECK (total_price >= 0),

                        status VARCHAR(30) NOT NULL DEFAULT 'PENDING_PAYMENT',

                        created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,

                        updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_orders_email
    ON orders(email);

CREATE INDEX idx_orders_status
    ON orders(status);
