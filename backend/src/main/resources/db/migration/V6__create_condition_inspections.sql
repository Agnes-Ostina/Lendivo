CREATE TABLE condition_inspections (
    id UUID NOT NULL DEFAULT gen_random_uuid(),
    reservation_id UUID NOT NULL,
    reservation_item_id UUID NOT NULL,
    rental_item_id UUID NOT NULL,
    inspection_type VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'NOT_STARTED',
    observed_condition VARCHAR(1000),
    condition_notes VARCHAR(2000),
    missing_accessories VARCHAR(1000),
    remarks VARCHAR(1000),
    initiated_by_user_id UUID NOT NULL,
    completed_by_user_id UUID,
    completed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_condition_inspections PRIMARY KEY (id),
    CONSTRAINT uq_condition_inspections_res_item_type UNIQUE (reservation_id, rental_item_id, inspection_type),
    CONSTRAINT fk_condition_inspections_reservation_id FOREIGN KEY (reservation_id)
        REFERENCES reservations (id) ON DELETE RESTRICT,
    CONSTRAINT fk_condition_inspections_reservation_item_id FOREIGN KEY (reservation_item_id)
        REFERENCES reservation_items (id) ON DELETE RESTRICT,
    CONSTRAINT fk_condition_inspections_rental_item_id FOREIGN KEY (rental_item_id)
        REFERENCES rental_items (id) ON DELETE RESTRICT,
    CONSTRAINT fk_condition_inspections_initiated_by FOREIGN KEY (initiated_by_user_id)
        REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_condition_inspections_completed_by FOREIGN KEY (completed_by_user_id)
        REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT chk_condition_inspections_type CHECK (inspection_type IN ('PICKUP', 'RETURN')),
    CONSTRAINT chk_condition_inspections_status CHECK (status IN ('NOT_STARTED', 'IN_PROGRESS', 'COMPLETED'))
);

CREATE INDEX idx_condition_inspections_reservation_id
    ON condition_inspections (reservation_id);

CREATE INDEX idx_condition_inspections_rental_item_id
    ON condition_inspections (rental_item_id);

CREATE INDEX idx_condition_inspections_res_type
    ON condition_inspections (reservation_id, inspection_type);

CREATE TABLE inspection_evidence (
    id UUID NOT NULL DEFAULT gen_random_uuid(),
    inspection_id UUID NOT NULL,
    object_key VARCHAR(512) NOT NULL,
    original_filename VARCHAR(255) NOT NULL,
    content_type VARCHAR(100) NOT NULL,
    file_size BIGINT NOT NULL,
    caption VARCHAR(300),
    uploaded_by_user_id UUID NOT NULL,
    uploaded_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_inspection_evidence PRIMARY KEY (id),
    CONSTRAINT uq_inspection_evidence_object_key UNIQUE (object_key),
    CONSTRAINT fk_inspection_evidence_inspection_id FOREIGN KEY (inspection_id)
        REFERENCES condition_inspections (id) ON DELETE CASCADE,
    CONSTRAINT fk_inspection_evidence_uploaded_by FOREIGN KEY (uploaded_by_user_id)
        REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT chk_inspection_evidence_object_key_not_blank CHECK (BTRIM(object_key) <> ''),
    CONSTRAINT chk_inspection_evidence_filename_not_blank CHECK (BTRIM(original_filename) <> ''),
    CONSTRAINT chk_inspection_evidence_content_type CHECK (content_type IN ('image/jpeg', 'image/png', 'image/webp')),
    CONSTRAINT chk_inspection_evidence_file_size_positive CHECK (file_size > 0)
);

CREATE INDEX idx_inspection_evidence_inspection_uploaded
    ON inspection_evidence (inspection_id, uploaded_at ASC);

CREATE TABLE inspection_acknowledgements (
    id UUID NOT NULL DEFAULT gen_random_uuid(),
    inspection_id UUID NOT NULL,
    party VARCHAR(20) NOT NULL,
    acknowledged_by_user_id UUID NOT NULL,
    note VARCHAR(500),
    acknowledged_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_inspection_acknowledgements PRIMARY KEY (id),
    CONSTRAINT uq_inspection_ack_inspection_party UNIQUE (inspection_id, party),
    CONSTRAINT fk_inspection_ack_inspection_id FOREIGN KEY (inspection_id)
        REFERENCES condition_inspections (id) ON DELETE CASCADE,
    CONSTRAINT fk_inspection_ack_user_id FOREIGN KEY (acknowledged_by_user_id)
        REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT chk_inspection_ack_party CHECK (party IN ('CUSTOMER', 'PROVIDER'))
);

CREATE INDEX idx_inspection_ack_inspection_id
    ON inspection_acknowledgements (inspection_id);
