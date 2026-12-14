-- Lendivo Notification Infrastructure (Issue #16)
-- Stores in-app notifications and email delivery outbox/tracking records
-- with database-level idempotency (idempotency_key + recipient_user_id + channel).

CREATE TABLE notifications (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    recipient_user_id   UUID NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
    notification_type   VARCHAR(60) NOT NULL,
    channel             VARCHAR(20) NOT NULL,
    idempotency_key     VARCHAR(200) NOT NULL,
    title               VARCHAR(200) NOT NULL,
    message             TEXT NOT NULL,
    related_entity_type VARCHAR(50),
    related_entity_id   UUID,
    action_url          VARCHAR(300),
    is_read             BOOLEAN NOT NULL DEFAULT FALSE,
    read_at             TIMESTAMPTZ,
    delivery_status     VARCHAR(20) NOT NULL,
    attempt_count       INTEGER NOT NULL DEFAULT 0,
    last_attempt_at     TIMESTAMPTZ,
    failure_reason      VARCHAR(500),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_notifications_event_recipient_channel
        UNIQUE (idempotency_key, recipient_user_id, channel),
    CONSTRAINT chk_notifications_channel
        CHECK (channel IN ('IN_APP', 'EMAIL')),
    CONSTRAINT chk_notifications_delivery_status
        CHECK (delivery_status IN ('DELIVERED', 'PENDING', 'SENT', 'FAILED', 'SKIPPED')),
    CONSTRAINT chk_notifications_attempt_count
        CHECK (attempt_count >= 0),
    CONSTRAINT chk_notifications_title_non_blank
        CHECK (BTRIM(title) <> ''),
    CONSTRAINT chk_notifications_message_non_blank
        CHECK (BTRIM(message) <> ''),
    CONSTRAINT chk_notifications_idempotency_key_non_blank
        CHECK (BTRIM(idempotency_key) <> '')
);

CREATE INDEX idx_notifications_recipient_channel_created
    ON notifications (recipient_user_id, channel, created_at DESC);

CREATE INDEX idx_notifications_recipient_unread
    ON notifications (recipient_user_id, channel, is_read)
    WHERE channel = 'IN_APP' AND is_read = FALSE;

CREATE INDEX idx_notifications_email_retry
    ON notifications (channel, delivery_status, attempt_count, created_at)
    WHERE channel = 'EMAIL' AND delivery_status IN ('PENDING', 'FAILED');

CREATE INDEX idx_notifications_related_entity
    ON notifications (related_entity_type, related_entity_id);
