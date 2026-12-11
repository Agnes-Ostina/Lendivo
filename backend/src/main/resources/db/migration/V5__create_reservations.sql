CREATE TABLE reservations (
    id UUID NOT NULL DEFAULT gen_random_uuid(),
    reservation_reference VARCHAR(40) NOT NULL,
    customer_id UUID NOT NULL,
    provider_user_id UUID NOT NULL,
    provider_type VARCHAR(30) NOT NULL,
    shop_id UUID,
    provider_profile_id UUID NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'RESERVED',
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    rental_days INTEGER NOT NULL,
    total_rental_amount NUMERIC(12, 2) NOT NULL,
    total_deposit_amount NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    notes VARCHAR(1000),
    cancelled_at TIMESTAMPTZ,
    cancellation_reason VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_reservations PRIMARY KEY (id),
    CONSTRAINT uq_reservations_reference UNIQUE (reservation_reference),
    CONSTRAINT fk_reservations_customer_id FOREIGN KEY (customer_id)
        REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_reservations_provider_user_id FOREIGN KEY (provider_user_id)
        REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_reservations_shop_id FOREIGN KEY (shop_id)
        REFERENCES shops (id) ON DELETE RESTRICT,
    CONSTRAINT fk_reservations_provider_profile_id FOREIGN KEY (provider_profile_id)
        REFERENCES provider_profiles (id) ON DELETE RESTRICT,
    CONSTRAINT chk_reservations_reference_not_blank CHECK (BTRIM(reservation_reference) <> ''),
    CONSTRAINT chk_reservations_provider_type CHECK (provider_type IN ('SHOP', 'INDIVIDUAL_LENDER')),
    CONSTRAINT chk_reservations_shop_consistency CHECK (
        (provider_type = 'SHOP' AND shop_id IS NOT NULL)
        OR
        (provider_type = 'INDIVIDUAL_LENDER' AND shop_id IS NULL)
    ),
    CONSTRAINT chk_reservations_status CHECK (
        status IN (
            'RESERVED',
            'ADVANCE_PAID',
            'RENTED',
            'RETURNED',
            'QUALITY_TEST',
            'FINAL_SETTLEMENT',
            'CANCELLED'
        )
    ),
    CONSTRAINT chk_reservations_date_range CHECK (end_date > start_date),
    CONSTRAINT chk_reservations_rental_days_positive CHECK (rental_days > 0),
    CONSTRAINT chk_reservations_total_rental_positive CHECK (total_rental_amount > 0),
    CONSTRAINT chk_reservations_total_deposit_non_negative CHECK (total_deposit_amount >= 0)
);

CREATE INDEX idx_reservations_customer_created
    ON reservations (customer_id, created_at DESC);

CREATE INDEX idx_reservations_provider_created
    ON reservations (provider_user_id, created_at DESC);

CREATE INDEX idx_reservations_status_dates
    ON reservations (status, start_date, end_date);

CREATE TABLE reservation_items (
    id UUID NOT NULL DEFAULT gen_random_uuid(),
    reservation_id UUID NOT NULL,
    rental_item_id UUID NOT NULL,
    item_name_snapshot VARCHAR(150) NOT NULL,
    quantity INTEGER NOT NULL,
    unit_rental_rate NUMERIC(12, 2) NOT NULL,
    rental_rate_unit VARCHAR(20) NOT NULL,
    deposit_per_unit NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    line_rental_total NUMERIC(12, 2) NOT NULL,
    line_deposit_total NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_reservation_items PRIMARY KEY (id),
    CONSTRAINT uq_reservation_items_res_item UNIQUE (reservation_id, rental_item_id),
    CONSTRAINT fk_reservation_items_reservation_id FOREIGN KEY (reservation_id)
        REFERENCES reservations (id) ON DELETE CASCADE,
    CONSTRAINT fk_reservation_items_rental_item_id FOREIGN KEY (rental_item_id)
        REFERENCES rental_items (id) ON DELETE RESTRICT,
    CONSTRAINT chk_reservation_items_name_not_blank CHECK (BTRIM(item_name_snapshot) <> ''),
    CONSTRAINT chk_reservation_items_quantity_positive CHECK (quantity > 0),
    CONSTRAINT chk_reservation_items_unit_rate_positive CHECK (unit_rental_rate > 0),
    CONSTRAINT chk_reservation_items_rate_unit CHECK (rental_rate_unit IN ('HOURLY', 'DAILY', 'WEEKLY')),
    CONSTRAINT chk_reservation_items_deposit_non_negative CHECK (deposit_per_unit >= 0),
    CONSTRAINT chk_reservation_items_line_rental_positive CHECK (line_rental_total > 0),
    CONSTRAINT chk_reservation_items_line_deposit_non_negative CHECK (line_deposit_total >= 0)
);

CREATE INDEX idx_reservation_items_rental_item_id
    ON reservation_items (rental_item_id);

CREATE INDEX idx_reservation_items_reservation_id
    ON reservation_items (reservation_id);

CREATE TABLE reservation_status_history (
    id UUID NOT NULL DEFAULT gen_random_uuid(),
    reservation_id UUID NOT NULL,
    previous_status VARCHAR(30),
    new_status VARCHAR(30) NOT NULL,
    changed_by_user_id UUID NOT NULL,
    note VARCHAR(500),
    changed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_reservation_status_history PRIMARY KEY (id),
    CONSTRAINT fk_reservation_history_reservation_id FOREIGN KEY (reservation_id)
        REFERENCES reservations (id) ON DELETE CASCADE,
    CONSTRAINT fk_reservation_history_changed_by FOREIGN KEY (changed_by_user_id)
        REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT chk_reservation_history_prev_status CHECK (
        previous_status IS NULL OR previous_status IN (
            'RESERVED',
            'ADVANCE_PAID',
            'RENTED',
            'RETURNED',
            'QUALITY_TEST',
            'FINAL_SETTLEMENT',
            'CANCELLED'
        )
    ),
    CONSTRAINT chk_reservation_history_new_status CHECK (
        new_status IN (
            'RESERVED',
            'ADVANCE_PAID',
            'RENTED',
            'RETURNED',
            'QUALITY_TEST',
            'FINAL_SETTLEMENT',
            'CANCELLED'
        )
    )
);

CREATE INDEX idx_reservation_history_reservation_time
    ON reservation_status_history (reservation_id, changed_at ASC);
