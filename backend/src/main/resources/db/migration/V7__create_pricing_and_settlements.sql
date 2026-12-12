CREATE TABLE provider_pricing_rules (
    id UUID NOT NULL DEFAULT gen_random_uuid(),
    provider_profile_id UUID NOT NULL,
    shop_id UUID,
    rule_name VARCHAR(120) NOT NULL,
    rental_rate NUMERIC(12, 2) NOT NULL,
    rental_rate_unit VARCHAR(20) NOT NULL,
    min_rental_duration INTEGER NOT NULL DEFAULT 1,
    advance_payment_type VARCHAR(20) NOT NULL DEFAULT 'PERCENTAGE',
    advance_payment_value NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    refundable_deposit NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    late_fee_amount NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    late_fee_unit VARCHAR(20) NOT NULL DEFAULT 'DAILY',
    additional_charge_description VARCHAR(255),
    additional_charge_amount NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    effective_from DATE,
    effective_to DATE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_provider_pricing_rules PRIMARY KEY (id),
    CONSTRAINT fk_pricing_rules_provider_profile FOREIGN KEY (provider_profile_id)
        REFERENCES provider_profiles (id) ON DELETE RESTRICT,
    CONSTRAINT fk_pricing_rules_shop FOREIGN KEY (shop_id)
        REFERENCES shops (id) ON DELETE RESTRICT,
    CONSTRAINT chk_pricing_rules_name_not_blank CHECK (BTRIM(rule_name) <> ''),
    CONSTRAINT chk_pricing_rules_rate_positive CHECK (rental_rate > 0),
    CONSTRAINT chk_pricing_rules_rate_unit CHECK (rental_rate_unit IN ('HOURLY', 'DAILY', 'WEEKLY')),
    CONSTRAINT chk_pricing_rules_min_duration CHECK (min_rental_duration >= 1),
    CONSTRAINT chk_pricing_rules_advance_type CHECK (advance_payment_type IN ('PERCENTAGE', 'FIXED_AMOUNT')),
    CONSTRAINT chk_pricing_rules_advance_value CHECK (
        advance_payment_value >= 0
        AND (advance_payment_type <> 'PERCENTAGE' OR advance_payment_value <= 100.00)
    ),
    CONSTRAINT chk_pricing_rules_deposit_non_negative CHECK (refundable_deposit >= 0),
    CONSTRAINT chk_pricing_rules_late_fee_non_negative CHECK (late_fee_amount >= 0),
    CONSTRAINT chk_pricing_rules_late_fee_unit CHECK (late_fee_unit IN ('HOURLY', 'DAILY')),
    CONSTRAINT chk_pricing_rules_additional_non_negative CHECK (additional_charge_amount >= 0),
    CONSTRAINT chk_pricing_rules_effective_dates CHECK (
        effective_from IS NULL OR effective_to IS NULL OR effective_to >= effective_from
    )
);

CREATE INDEX idx_pricing_rules_provider_active
    ON provider_pricing_rules (provider_profile_id, active);

CREATE INDEX idx_pricing_rules_shop_active
    ON provider_pricing_rules (shop_id, active);

CREATE TABLE reservation_charge_breakdowns (
    id UUID NOT NULL DEFAULT gen_random_uuid(),
    reservation_id UUID NOT NULL,
    pricing_rule_id UUID,
    rental_duration_units INTEGER NOT NULL,
    rental_rate_unit VARCHAR(20) NOT NULL,
    rental_subtotal NUMERIC(12, 2) NOT NULL,
    advance_payment_type VARCHAR(20) NOT NULL DEFAULT 'PERCENTAGE',
    advance_payment_value NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    advance_amount_due NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    remaining_pickup_amount NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    refundable_deposit NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    additional_charge_description VARCHAR(255),
    additional_charges_total NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    late_fee_rate_snapshot NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    late_fee_unit_snapshot VARCHAR(20) NOT NULL DEFAULT 'DAILY',
    total_estimated_amount NUMERIC(12, 2) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_reservation_charge_breakdowns PRIMARY KEY (id),
    CONSTRAINT uq_charge_breakdowns_reservation UNIQUE (reservation_id),
    CONSTRAINT fk_charge_breakdowns_reservation FOREIGN KEY (reservation_id)
        REFERENCES reservations (id) ON DELETE CASCADE,
    CONSTRAINT fk_charge_breakdowns_pricing_rule FOREIGN KEY (pricing_rule_id)
        REFERENCES provider_pricing_rules (id) ON DELETE SET NULL,
    CONSTRAINT chk_charge_breakdowns_duration CHECK (rental_duration_units >= 1),
    CONSTRAINT chk_charge_breakdowns_rate_unit CHECK (rental_rate_unit IN ('HOURLY', 'DAILY', 'WEEKLY')),
    CONSTRAINT chk_charge_breakdowns_subtotal CHECK (rental_subtotal > 0),
    CONSTRAINT chk_charge_breakdowns_advance_type CHECK (advance_payment_type IN ('PERCENTAGE', 'FIXED_AMOUNT')),
    CONSTRAINT chk_charge_breakdowns_amounts CHECK (
        advance_payment_value >= 0
        AND advance_amount_due >= 0
        AND remaining_pickup_amount >= 0
        AND refundable_deposit >= 0
        AND additional_charges_total >= 0
        AND late_fee_rate_snapshot >= 0
        AND total_estimated_amount > 0
    ),
    CONSTRAINT chk_charge_breakdowns_late_unit CHECK (late_fee_unit_snapshot IN ('HOURLY', 'DAILY'))
);

CREATE TABLE rental_settlements (
    id UUID NOT NULL DEFAULT gen_random_uuid(),
    reservation_id UUID NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    agreed_return_at TIMESTAMPTZ NOT NULL,
    actual_return_at TIMESTAMPTZ,
    original_rental_amount NUMERIC(12, 2) NOT NULL,
    advance_amount NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    remaining_pickup_amount NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    refundable_deposit NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    additional_charges_total NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    late_fees_total NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    damage_deductions_total NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    total_deductions NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    total_payable_amount NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    amount_already_paid NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    remaining_amount_due NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    deposit_deducted_amount NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    final_refundable_amount NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    final_additional_amount_due NUMERIC(12, 2) NOT NULL DEFAULT 0.00,
    calculated_by_user_id UUID NOT NULL,
    finalized_by_user_id UUID,
    finalized_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_rental_settlements PRIMARY KEY (id),
    CONSTRAINT uq_rental_settlements_reservation UNIQUE (reservation_id),
    CONSTRAINT fk_rental_settlements_reservation FOREIGN KEY (reservation_id)
        REFERENCES reservations (id) ON DELETE CASCADE,
    CONSTRAINT fk_rental_settlements_calculated_by FOREIGN KEY (calculated_by_user_id)
        REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_rental_settlements_finalized_by FOREIGN KEY (finalized_by_user_id)
        REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT chk_rental_settlements_status CHECK (status IN ('DRAFT', 'FINALIZED')),
    CONSTRAINT chk_rental_settlements_non_negative CHECK (
        original_rental_amount >= 0
        AND advance_amount >= 0
        AND remaining_pickup_amount >= 0
        AND refundable_deposit >= 0
        AND additional_charges_total >= 0
        AND late_fees_total >= 0
        AND damage_deductions_total >= 0
        AND total_deductions >= 0
        AND total_payable_amount >= 0
        AND amount_already_paid >= 0
        AND remaining_amount_due >= 0
        AND deposit_deducted_amount >= 0
        AND final_refundable_amount >= 0
        AND final_additional_amount_due >= 0
    )
);

CREATE INDEX idx_rental_settlements_status
    ON rental_settlements (status);

CREATE TABLE settlement_line_items (
    id UUID NOT NULL DEFAULT gen_random_uuid(),
    settlement_id UUID NOT NULL,
    line_type VARCHAR(30) NOT NULL,
    amount NUMERIC(12, 2) NOT NULL,
    description VARCHAR(500) NOT NULL,
    rental_item_id UUID,
    inspection_id UUID,
    recorded_by_user_id UUID NOT NULL,
    recorded_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_settlement_line_items PRIMARY KEY (id),
    CONSTRAINT fk_settlement_items_settlement FOREIGN KEY (settlement_id)
        REFERENCES rental_settlements (id) ON DELETE CASCADE,
    CONSTRAINT fk_settlement_items_rental_item FOREIGN KEY (rental_item_id)
        REFERENCES rental_items (id) ON DELETE RESTRICT,
    CONSTRAINT fk_settlement_items_inspection FOREIGN KEY (inspection_id)
        REFERENCES condition_inspections (id) ON DELETE SET NULL,
    CONSTRAINT fk_settlement_items_recorded_by FOREIGN KEY (recorded_by_user_id)
        REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT chk_settlement_items_type CHECK (
        line_type IN ('ADDITIONAL_CHARGE', 'LATE_FEE', 'DAMAGE_DEDUCTION')
    ),
    CONSTRAINT chk_settlement_items_amount_positive CHECK (amount > 0),
    CONSTRAINT chk_settlement_items_description_not_blank CHECK (BTRIM(description) <> '')
);

CREATE INDEX idx_settlement_line_items_settlement_time
    ON settlement_line_items (settlement_id, recorded_at ASC);
