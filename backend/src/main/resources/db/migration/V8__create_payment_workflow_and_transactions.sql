-- Issue #13: Payment workflow, PayHere Sandbox integration, pay-at-shop confirmations,
-- and auditable transaction / attempt / callback records.
-- All monetary values use NUMERIC(12, 2); no card credentials (PAN, CVV, PIN, expiry) are stored.

CREATE TABLE provider_payment_settings (
    id                      UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    provider_profile_id     UUID        NOT NULL UNIQUE REFERENCES provider_profiles(id) ON DELETE RESTRICT,
    online_payment_enabled  BOOLEAN     NOT NULL DEFAULT TRUE,
    pay_at_shop_enabled     BOOLEAN     NOT NULL DEFAULT FALSE,
    updated_by_user_id      UUID        REFERENCES users(id) ON DELETE SET NULL,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_provider_payment_settings_any_enabled
        CHECK (online_payment_enabled OR pay_at_shop_enabled)
);

CREATE INDEX idx_provider_payment_settings_profile
    ON provider_payment_settings (provider_profile_id);

CREATE TABLE payment_transactions (
    id                          UUID           PRIMARY KEY DEFAULT gen_random_uuid(),
    reservation_id              UUID           NOT NULL REFERENCES reservations(id) ON DELETE RESTRICT,
    charge_breakdown_id         UUID           REFERENCES reservation_charge_breakdowns(id) ON DELETE RESTRICT,
    settlement_id               UUID           REFERENCES rental_settlements(id) ON DELETE RESTRICT,
    customer_id                 UUID           NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    provider_user_id            UUID           NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    provider_profile_id         UUID           NOT NULL REFERENCES provider_profiles(id) ON DELETE RESTRICT,
    payment_method              VARCHAR(30)    NOT NULL,
    payment_purpose             VARCHAR(30)    NOT NULL,
    amount                      NUMERIC(12, 2) NOT NULL,
    currency                    VARCHAR(10)    NOT NULL DEFAULT 'LKR',
    internal_reference          VARCHAR(60)    NOT NULL UNIQUE,
    external_gateway_reference  VARCHAR(120),
    status                      VARCHAR(30)    NOT NULL DEFAULT 'PENDING',
    gateway_name                VARCHAR(30)    NOT NULL,
    failure_reason              VARCHAR(500),
    succeeded_at                TIMESTAMPTZ,
    created_at                  TIMESTAMPTZ    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at                  TIMESTAMPTZ    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_payment_tx_method
        CHECK (payment_method IN ('PAYHERE_ONLINE', 'PAY_AT_SHOP')),
    CONSTRAINT chk_payment_tx_purpose
        CHECK (payment_purpose IN ('ADVANCE_PAYMENT', 'REMAINING_PICKUP', 'ADDITIONAL_CHARGES', 'FINAL_SETTLEMENT')),
    CONSTRAINT chk_payment_tx_amount
        CHECK (amount > 0),
    CONSTRAINT chk_payment_tx_currency
        CHECK (char_length(btrim(currency)) >= 3),
    CONSTRAINT chk_payment_tx_status
        CHECK (status IN ('PENDING', 'SUCCEEDED', 'FAILED', 'CANCELLED', 'CHARGED_BACK')),
    CONSTRAINT chk_payment_tx_gateway
        CHECK (gateway_name IN ('PAYHERE_SANDBOX', 'PHYSICAL_SHOP'))
);

CREATE UNIQUE INDEX uq_payment_tx_succeeded_per_stage
    ON payment_transactions (reservation_id, payment_purpose)
    WHERE status = 'SUCCEEDED';

CREATE UNIQUE INDEX uq_payment_tx_external_ref
    ON payment_transactions (gateway_name, external_gateway_reference)
    WHERE external_gateway_reference IS NOT NULL;

CREATE INDEX idx_payment_tx_reservation
    ON payment_transactions (reservation_id, created_at DESC);

CREATE INDEX idx_payment_tx_customer
    ON payment_transactions (customer_id, created_at DESC);

CREATE INDEX idx_payment_tx_provider
    ON payment_transactions (provider_user_id, created_at DESC);

CREATE INDEX idx_payment_tx_status
    ON payment_transactions (status, created_at DESC);

CREATE TABLE payment_attempts (
    id                   UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    transaction_id       UUID        NOT NULL REFERENCES payment_transactions(id) ON DELETE CASCADE,
    attempt_number       INTEGER     NOT NULL,
    gateway_reference    VARCHAR(120),
    attempt_status       VARCHAR(30) NOT NULL DEFAULT 'INITIATED',
    gateway_status_code  VARCHAR(20),
    safe_gateway_message VARCHAR(500),
    initiated_at         TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    completed_at         TIMESTAMPTZ,
    CONSTRAINT uq_payment_attempts_tx_number UNIQUE (transaction_id, attempt_number),
    CONSTRAINT chk_payment_attempts_number CHECK (attempt_number >= 1),
    CONSTRAINT chk_payment_attempts_status
        CHECK (attempt_status IN ('INITIATED', 'PENDING', 'SUCCEEDED', 'FAILED', 'CANCELLED', 'CHARGED_BACK'))
);

CREATE INDEX idx_payment_attempts_tx
    ON payment_attempts (transaction_id, attempt_number ASC);

CREATE TABLE payment_gateway_callbacks (
    id                      UUID           PRIMARY KEY DEFAULT gen_random_uuid(),
    transaction_id          UUID           REFERENCES payment_transactions(id) ON DELETE SET NULL,
    gateway_name            VARCHAR(30)    NOT NULL DEFAULT 'PAYHERE_SANDBOX',
    gateway_event_reference VARCHAR(120),
    order_reference         VARCHAR(60),
    payload_fingerprint     VARCHAR(64)    NOT NULL,
    gateway_status_code     VARCHAR(20),
    reported_amount         NUMERIC(12, 2),
    reported_currency       VARCHAR(10),
    signature_valid         BOOLEAN        NOT NULL DEFAULT FALSE,
    processing_status       VARCHAR(40)    NOT NULL,
    processing_result       VARCHAR(500)   NOT NULL,
    received_at             TIMESTAMPTZ    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_payment_cb_processing_status
        CHECK (processing_status IN (
            'PROCESSED',
            'DUPLICATE_IGNORED',
            'REJECTED_INVALID_SIGNATURE',
            'REJECTED_INVALID_MERCHANT',
            'REJECTED_UNKNOWN_ORDER',
            'REJECTED_AMOUNT_MISMATCH',
            'REJECTED_CURRENCY_MISMATCH',
            'IGNORED_ALREADY_SUCCEEDED',
            'REJECTED_INVALID_PAYLOAD'
        ))
);

CREATE INDEX idx_payment_cb_transaction
    ON payment_gateway_callbacks (transaction_id, received_at DESC);

CREATE INDEX idx_payment_cb_fingerprint
    ON payment_gateway_callbacks (payload_fingerprint);

CREATE INDEX idx_payment_cb_order_ref
    ON payment_gateway_callbacks (order_reference);

CREATE TABLE physical_payment_confirmations (
    id                   UUID           PRIMARY KEY DEFAULT gen_random_uuid(),
    transaction_id       UUID           NOT NULL UNIQUE REFERENCES payment_transactions(id) ON DELETE RESTRICT,
    reservation_id       UUID           NOT NULL REFERENCES reservations(id) ON DELETE RESTRICT,
    payment_purpose      VARCHAR(30)    NOT NULL,
    confirmed_amount     NUMERIC(12, 2) NOT NULL,
    currency             VARCHAR(10)    NOT NULL DEFAULT 'LKR',
    confirmed_by_user_id UUID           NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    receipt_reference    VARCHAR(100),
    notes                VARCHAR(500),
    confirmed_at         TIMESTAMPTZ    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_physical_confirm_purpose
        CHECK (payment_purpose IN ('ADVANCE_PAYMENT', 'REMAINING_PICKUP', 'ADDITIONAL_CHARGES', 'FINAL_SETTLEMENT')),
    CONSTRAINT chk_physical_confirm_amount
        CHECK (confirmed_amount > 0)
);

CREATE INDEX idx_physical_confirm_reservation
    ON physical_payment_confirmations (reservation_id, confirmed_at DESC);

CREATE INDEX idx_physical_confirm_actor
    ON physical_payment_confirmations (confirmed_by_user_id);
