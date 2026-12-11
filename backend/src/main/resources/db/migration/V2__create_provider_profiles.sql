CREATE TABLE provider_profiles (
    id UUID NOT NULL DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL,
    provider_type VARCHAR(30) NOT NULL,
    display_name VARCHAR(150) NOT NULL,
    contact_person_name VARCHAR(150),
    contact_email VARCHAR(255) NOT NULL,
    contact_phone VARCHAR(30) NOT NULL,
    address_line VARCHAR(255) NOT NULL,
    city VARCHAR(100) NOT NULL,
    district VARCHAR(100) NOT NULL,
    postal_code VARCHAR(20),
    description VARCHAR(1000),
    nic_number VARCHAR(20),
    verification_status VARCHAR(20) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_provider_profiles PRIMARY KEY (id),
    CONSTRAINT fk_provider_profiles_user_id FOREIGN KEY (user_id)
        REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT uq_provider_profiles_user_type UNIQUE (user_id, provider_type),
    CONSTRAINT chk_provider_profiles_type CHECK (
        provider_type IN ('SHOP_OWNER', 'INDIVIDUAL_LENDER', 'RELOCATION_SELLER')
    ),
    CONSTRAINT chk_provider_profiles_verification_status CHECK (
        verification_status IN ('PENDING', 'APPROVED', 'REJECTED', 'NOT_REQUIRED')
    ),
    CONSTRAINT chk_provider_profiles_display_name_not_blank CHECK (BTRIM(display_name) <> ''),
    CONSTRAINT chk_provider_profiles_contact_email_not_blank CHECK (BTRIM(contact_email) <> ''),
    CONSTRAINT chk_provider_profiles_contact_phone_not_blank CHECK (BTRIM(contact_phone) <> ''),
    CONSTRAINT chk_provider_profiles_address_not_blank CHECK (BTRIM(address_line) <> ''),
    CONSTRAINT chk_provider_profiles_city_not_blank CHECK (BTRIM(city) <> ''),
    CONSTRAINT chk_provider_profiles_district_not_blank CHECK (BTRIM(district) <> ''),
    CONSTRAINT chk_provider_profiles_nic_not_blank CHECK (nic_number IS NULL OR BTRIM(nic_number) <> '')
);

CREATE INDEX idx_provider_profiles_user_id
    ON provider_profiles (user_id);

CREATE INDEX idx_provider_profiles_type_status
    ON provider_profiles (provider_type, verification_status);
