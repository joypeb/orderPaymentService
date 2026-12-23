-- SPEC-001 frozen. Amounts are in minor units.
CREATE TABLE inventory (
    product_id varchar(64) PRIMARY KEY CHECK (btrim(product_id) <> ''),
    available_quantity integer NOT NULL CHECK (available_quantity >= 0),
    version bigint NOT NULL DEFAULT 0 CHECK (version >= 0),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE orders (
    id uuid PRIMARY KEY,
    idempotency_key varchar(128) NOT NULL UNIQUE CHECK (btrim(idempotency_key) <> ''),
    product_id varchar(64) NOT NULL REFERENCES inventory (product_id),
    quantity integer NOT NULL CHECK (quantity > 0),
    total_amount bigint NOT NULL CHECK (total_amount > 0),
    currency varchar(3) NOT NULL DEFAULT 'GBP' CHECK (currency ~ '^[A-Z]{3}$'),
    status varchar(32) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'PAID', 'CANCELLED', 'EXPIRED')),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (id, total_amount, currency)
);

CREATE TABLE payments (
    id uuid PRIMARY KEY,
    order_id uuid NOT NULL,
    idempotency_key varchar(128) NOT NULL UNIQUE CHECK (btrim(idempotency_key) <> ''),
    amount bigint NOT NULL CHECK (amount > 0),
    currency varchar(3) NOT NULL DEFAULT 'GBP',
    status varchar(32) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'SUCCEEDED', 'FAILED')),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    FOREIGN KEY (order_id, amount, currency) REFERENCES orders (id, total_amount, currency)
);

CREATE UNIQUE INDEX uq_payments_order_succeeded ON payments (order_id) WHERE status = 'SUCCEEDED';

CREATE TABLE outbox_events (
    id uuid PRIMARY KEY,
    payment_id uuid NOT NULL REFERENCES payments (id),
    event_type varchar(64) NOT NULL CHECK (event_type = 'payment.succeeded'),
    payload jsonb NOT NULL CHECK (jsonb_typeof(payload) = 'object'),
    status varchar(32) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'PUBLISHED')),
    created_at timestamptz NOT NULL DEFAULT now(),
    published_at timestamptz,
    next_attempt_at timestamptz NOT NULL DEFAULT now(),
    claim_token uuid,
    UNIQUE (payment_id, event_type),
    CHECK ((status = 'PUBLISHED') = (published_at IS NOT NULL)),
    CHECK (status = 'PENDING' OR claim_token IS NULL)
);

CREATE INDEX idx_outbox_pending ON outbox_events (next_attempt_at, id) WHERE status = 'PENDING';

CREATE TABLE webhook_deliveries (
    id uuid PRIMARY KEY,
    event_id uuid NOT NULL UNIQUE REFERENCES outbox_events (id),
    target_url varchar(512) NOT NULL CHECK (btrim(target_url) <> ''),
    status varchar(32) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'RETRYING', 'DELIVERED', 'DEAD')),
    attempt_count integer NOT NULL DEFAULT 0 CHECK (attempt_count >= 0),
    next_attempt_at timestamptz DEFAULT now(),
    claim_token uuid,
    last_http_status integer CHECK (last_http_status BETWEEN 100 AND 599),
    last_error text,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CHECK ((status IN ('PENDING', 'RETRYING')) = (next_attempt_at IS NOT NULL)),
    CHECK (next_attempt_at IS NOT NULL OR claim_token IS NULL)
);

CREATE INDEX idx_webhook_retry ON webhook_deliveries (next_attempt_at, id) WHERE status IN ('PENDING', 'RETRYING');
