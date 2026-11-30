
ALTER TABLE orders
    ADD COLUMN payanyway_operation_id VARCHAR(128);

CREATE UNIQUE INDEX ux_orders_payanyway_operation_id
    ON orders (payanyway_operation_id)
    WHERE payanyway_operation_id IS NOT NULL;
