-- Issue #14: Relocation sell-to-shop workflow (submissions, Silo image metadata,
-- offers, shop review decisions, status history, and traceable inventory conversion).

CREATE TABLE relocation_submissions (
    id                       UUID           PRIMARY KEY DEFAULT gen_random_uuid(),
    submission_reference     VARCHAR(40)    NOT NULL UNIQUE,
    seller_user_id           UUID           NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    seller_profile_id        UUID           REFERENCES provider_profiles(id) ON DELETE SET NULL,
    assigned_shop_id         UUID           NOT NULL REFERENCES shops(id) ON DELETE RESTRICT,
    category_id              BIGINT         NOT NULL REFERENCES item_categories(id) ON DELETE RESTRICT,
    item_title               VARCHAR(150)   NOT NULL,
    item_description         VARCHAR(3000)  NOT NULL,
    brand_or_model           VARCHAR(120),
    item_condition           VARCHAR(30)    NOT NULL,
    existing_defects         VARCHAR(1500),
    condition_notes          VARCHAR(1500),
    expected_selling_price   NUMERIC(12, 2),
    currency                 VARCHAR(10)    NOT NULL DEFAULT 'LKR',
    contact_name             VARCHAR(150)   NOT NULL,
    contact_phone            VARCHAR(30)    NOT NULL,
    preferred_contact_method VARCHAR(20)    NOT NULL DEFAULT 'PHONE',
    collection_address       VARCHAR(500)   NOT NULL,
    collection_city          VARCHAR(100)   NOT NULL,
    collection_instructions  VARCHAR(1000),
    additional_notes         VARCHAR(1500),
    latest_info_request      VARCHAR(1500),
    latest_seller_response   VARCHAR(1500),
    status                   VARCHAR(40)    NOT NULL DEFAULT 'SUBMITTED',
    converted_rental_item_id UUID           UNIQUE REFERENCES rental_items(id) ON DELETE RESTRICT,
    converted_by_user_id     UUID           REFERENCES users(id) ON DELETE SET NULL,
    converted_at             TIMESTAMPTZ,
    created_at               TIMESTAMPTZ    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at               TIMESTAMPTZ    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_relocation_sub_condition
        CHECK (item_condition IN ('NEW', 'LIKE_NEW', 'GOOD', 'FAIR', 'POOR')),
    CONSTRAINT chk_relocation_sub_expected_price
        CHECK (expected_selling_price IS NULL OR expected_selling_price > 0),
    CONSTRAINT chk_relocation_sub_contact_method
        CHECK (preferred_contact_method IN ('PHONE', 'WHATSAPP', 'EMAIL')),
    CONSTRAINT chk_relocation_sub_status
        CHECK (status IN (
            'SUBMITTED',
            'UNDER_REVIEW',
            'MORE_INFORMATION_REQUIRED',
            'INFORMATION_PROVIDED',
            'OFFER_MADE',
            'OFFER_ACCEPTED',
            'OFFER_DECLINED',
            'SHOP_ACCEPTED',
            'REJECTED',
            'WITHDRAWN',
            'COMPLETED'
        ))
);

CREATE INDEX idx_relocation_sub_seller
    ON relocation_submissions (seller_user_id, created_at DESC);

CREATE INDEX idx_relocation_sub_shop
    ON relocation_submissions (assigned_shop_id, created_at DESC);

CREATE INDEX idx_relocation_sub_status
    ON relocation_submissions (status, created_at DESC);

CREATE TABLE relocation_submission_images (
    id                  UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    submission_id       UUID         NOT NULL REFERENCES relocation_submissions(id) ON DELETE CASCADE,
    object_key          VARCHAR(512) NOT NULL UNIQUE,
    original_filename   VARCHAR(255) NOT NULL,
    content_type        VARCHAR(100) NOT NULL,
    file_size_bytes     BIGINT       NOT NULL,
    sort_order          INTEGER      NOT NULL DEFAULT 0,
    uploaded_by_user_id UUID         NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    uploaded_at         TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_relocation_img_size CHECK (file_size_bytes > 0)
);

CREATE INDEX idx_relocation_img_submission
    ON relocation_submission_images (submission_id, sort_order ASC, uploaded_at ASC);

CREATE TABLE relocation_offers (
    id                   UUID           PRIMARY KEY DEFAULT gen_random_uuid(),
    submission_id        UUID           NOT NULL REFERENCES relocation_submissions(id) ON DELETE CASCADE,
    shop_id              UUID           NOT NULL REFERENCES shops(id) ON DELETE RESTRICT,
    offered_by_user_id   UUID           NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    offer_amount         NUMERIC(12, 2) NOT NULL,
    currency             VARCHAR(10)    NOT NULL DEFAULT 'LKR',
    offer_notes          VARCHAR(1500),
    status               VARCHAR(20)    NOT NULL DEFAULT 'PENDING',
    expires_at           TIMESTAMPTZ,
    responded_by_user_id UUID           REFERENCES users(id) ON DELETE SET NULL,
    response_note        VARCHAR(1000),
    responded_at         TIMESTAMPTZ,
    created_at           TIMESTAMPTZ    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_relocation_offer_amount CHECK (offer_amount > 0),
    CONSTRAINT chk_relocation_offer_status
        CHECK (status IN ('PENDING', 'ACCEPTED', 'DECLINED', 'EXPIRED', 'WITHDRAWN'))
);

CREATE UNIQUE INDEX uq_relocation_offers_pending_per_sub
    ON relocation_offers (submission_id)
    WHERE status = 'PENDING';

CREATE UNIQUE INDEX uq_relocation_offers_accepted_per_sub
    ON relocation_offers (submission_id)
    WHERE status = 'ACCEPTED';

CREATE INDEX idx_relocation_offers_submission
    ON relocation_offers (submission_id, created_at DESC);

CREATE TABLE relocation_review_decisions (
    id                 UUID           PRIMARY KEY DEFAULT gen_random_uuid(),
    submission_id      UUID           NOT NULL REFERENCES relocation_submissions(id) ON DELETE CASCADE,
    shop_id            UUID           NOT NULL REFERENCES shops(id) ON DELETE RESTRICT,
    decision_type      VARCHAR(30)    NOT NULL,
    decided_by_user_id UUID           NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    reason             VARCHAR(1500),
    offer_amount       NUMERIC(12, 2),
    decided_at         TIMESTAMPTZ    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_relocation_decision_type
        CHECK (decision_type IN (
            'START_REVIEW',
            'REQUEST_MORE_INFO',
            'MAKE_OFFER',
            'SHOP_ACCEPT',
            'REJECT',
            'CONVERT_TO_INVENTORY'
        )),
    CONSTRAINT chk_relocation_decision_offer_amount
        CHECK (offer_amount IS NULL OR offer_amount > 0)
);

CREATE INDEX idx_relocation_decisions_submission
    ON relocation_review_decisions (submission_id, decided_at DESC);

CREATE TABLE relocation_status_history (
    id                 UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    submission_id      UUID          NOT NULL REFERENCES relocation_submissions(id) ON DELETE CASCADE,
    previous_status    VARCHAR(40),
    new_status         VARCHAR(40)   NOT NULL,
    changed_by_user_id UUID          NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    note               VARCHAR(1500),
    changed_at         TIMESTAMPTZ   NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_relocation_history_submission
    ON relocation_status_history (submission_id, changed_at ASC);
