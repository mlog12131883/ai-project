CREATE TABLE customers (
    id VARCHAR(32) PRIMARY KEY,
    name VARCHAR(120) NOT NULL
);

CREATE TABLE products (
    id VARCHAR(32) PRIMARY KEY,
    name VARCHAR(200) NOT NULL,
    price_won BIGINT NOT NULL CHECK (price_won >= 0)
);

CREATE TABLE orders (
    id VARCHAR(32) PRIMARY KEY,
    customer_id VARCHAR(32) NOT NULL REFERENCES customers(id),
    status VARCHAR(32) NOT NULL CHECK (status IN ('결제 완료', '배송 중', '배송 완료', '결제 취소 완료', '반품 접수 완료')),
    version BIGINT NOT NULL DEFAULT 0 CHECK (version >= 0),
    delivered_on DATE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE order_items (
    order_id VARCHAR(32) NOT NULL REFERENCES orders(id),
    line_number INTEGER NOT NULL CHECK (line_number > 0),
    product_id VARCHAR(32) NOT NULL REFERENCES products(id),
    product_name VARCHAR(200) NOT NULL,
    unit_price_won BIGINT NOT NULL CHECK (unit_price_won >= 0),
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    PRIMARY KEY (order_id, line_number)
);

CREATE TABLE payments (
    id VARCHAR(32) PRIMARY KEY,
    order_id VARCHAR(32) NOT NULL UNIQUE REFERENCES orders(id),
    amount_won BIGINT NOT NULL CHECK (amount_won >= 0),
    status VARCHAR(16) NOT NULL CHECK (status IN ('PAID', 'CANCELLED')),
    paid_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    cancelled_at TIMESTAMP WITH TIME ZONE,
    CHECK ((status = 'PAID' AND cancelled_at IS NULL)
        OR (status = 'CANCELLED' AND cancelled_at IS NOT NULL))
);

CREATE TABLE return_requests (
    order_id VARCHAR(32) PRIMARY KEY REFERENCES orders(id),
    policy_version INTEGER NOT NULL CHECK (policy_version > 0),
    requested_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE order_events (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_id VARCHAR(32) NOT NULL REFERENCES orders(id),
    action VARCHAR(16) NOT NULL CHECK (action IN ('cancel', 'return', 'ship')),
    description VARCHAR(100) NOT NULL,
    policy_version INTEGER CHECK (policy_version > 0),
    occurred_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (order_id, action)
);
CREATE INDEX order_events_order_id ON order_events (order_id, id);
