-- Issue #15: Admin dashboard, listing moderation status (DEACTIVATED),
-- provider verification audit metadata, and immutable admin audit logs.

ALTER TABLE rental_items
    DROP CONSTRAINT chk_rental_items_listing_status;

ALTER TABLE rental_items
    ADD CONSTRAINT chk_rental_items_listing_status
        CHECK (listing_status IN ('DRAFT', 'PUBLISHED', 'UNPUBLISHED', 'DEACTIVATED'));

ALTER TABLE rental_items
    ADD COLUMN moderation_reason VARCHAR(1000),
    ADD COLUMN moderated_by_user_id UUID REFERENCES users(id) ON DELETE SET NULL,
    ADD COLUMN moderated_at TIMESTAMPTZ;

ALTER TABLE provider_profiles
    ADD COLUMN verification_note VARCHAR(1000),
    ADD COLUMN verified_by_user_id UUID REFERENCES users(id) ON DELETE SET NULL,
    ADD COLUMN verified_at TIMESTAMPTZ;

CREATE TABLE admin_audit_logs (
    id                 UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    admin_user_id      UUID         NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    action_type        VARCHAR(50)  NOT NULL,
    target_entity_type VARCHAR(40)  NOT NULL,
    target_entity_id   UUID         NOT NULL,
    previous_status    VARCHAR(40),
    new_status         VARCHAR(40),
    reason             VARCHAR(1000),
    summary            VARCHAR(500) NOT NULL,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_admin_audit_action_type
        CHECK (action_type IN (
            'ACCOUNT_DISABLED',
            'ACCOUNT_REACTIVATED',
            'PROVIDER_APPROVED',
            'PROVIDER_REJECTED',
            'LISTING_DEACTIVATED',
            'LISTING_REACTIVATED'
        )),
    CONSTRAINT chk_admin_audit_target_entity_type
        CHECK (target_entity_type IN ('USER', 'PROVIDER_PROFILE', 'RENTAL_ITEM'))
);

CREATE INDEX idx_admin_audit_created_at
    ON admin_audit_logs (created_at DESC);

CREATE INDEX idx_admin_audit_admin_user
    ON admin_audit_logs (admin_user_id, created_at DESC);

CREATE INDEX idx_admin_audit_action_type
    ON admin_audit_logs (action_type, created_at DESC);

CREATE INDEX idx_admin_audit_target
    ON admin_audit_logs (target_entity_type, target_entity_id, created_at DESC);
