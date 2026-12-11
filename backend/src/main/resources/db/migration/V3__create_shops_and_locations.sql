CREATE TABLE shops (
    id UUID NOT NULL DEFAULT gen_random_uuid(),
    provider_profile_id UUID NOT NULL,
    name VARCHAR(150) NOT NULL,
    description VARCHAR(2000),
    contact_phone VARCHAR(30) NOT NULL,
    contact_email VARCHAR(255),
    rental_terms VARCHAR(4000),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_shops PRIMARY KEY (id),
    CONSTRAINT fk_shops_provider_profile_id FOREIGN KEY (provider_profile_id)
        REFERENCES provider_profiles (id) ON DELETE RESTRICT,
    CONSTRAINT chk_shops_name_not_blank CHECK (BTRIM(name) <> ''),
    CONSTRAINT chk_shops_contact_phone_not_blank CHECK (BTRIM(contact_phone) <> ''),
    CONSTRAINT chk_shops_contact_email_not_blank CHECK (contact_email IS NULL OR BTRIM(contact_email) <> ''),
    CONSTRAINT chk_shops_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
);

CREATE INDEX idx_shops_provider_profile_id
    ON shops (provider_profile_id);

CREATE INDEX idx_shops_status
    ON shops (status);

CREATE UNIQUE INDEX uq_shops_provider_name_active
    ON shops (provider_profile_id, LOWER(BTRIM(name)))
    WHERE status = 'ACTIVE';

CREATE TABLE shop_locations (
    id UUID NOT NULL DEFAULT gen_random_uuid(),
    shop_id UUID NOT NULL,
    location_name VARCHAR(150) NOT NULL,
    address_line VARCHAR(255) NOT NULL,
    city VARCHAR(100) NOT NULL,
    district VARCHAR(100) NOT NULL,
    latitude NUMERIC(9, 6),
    longitude NUMERIC(9, 6),
    contact_phone VARCHAR(30),
    operating_hours VARCHAR(255) NOT NULL,
    is_primary BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT pk_shop_locations PRIMARY KEY (id),
    CONSTRAINT fk_shop_locations_shop_id FOREIGN KEY (shop_id)
        REFERENCES shops (id) ON DELETE RESTRICT,
    CONSTRAINT chk_shop_locations_name_not_blank CHECK (BTRIM(location_name) <> ''),
    CONSTRAINT chk_shop_locations_address_not_blank CHECK (BTRIM(address_line) <> ''),
    CONSTRAINT chk_shop_locations_city_not_blank CHECK (BTRIM(city) <> ''),
    CONSTRAINT chk_shop_locations_district_not_blank CHECK (BTRIM(district) <> ''),
    CONSTRAINT chk_shop_locations_hours_not_blank CHECK (BTRIM(operating_hours) <> ''),
    CONSTRAINT chk_shop_locations_contact_phone_not_blank CHECK (contact_phone IS NULL OR BTRIM(contact_phone) <> ''),
    CONSTRAINT chk_shop_locations_latitude_range CHECK (latitude IS NULL OR (latitude >= -90.0 AND latitude <= 90.0)),
    CONSTRAINT chk_shop_locations_longitude_range CHECK (longitude IS NULL OR (longitude >= -180.0 AND longitude <= 180.0)),
    CONSTRAINT chk_shop_locations_coordinates_pair CHECK (
        (latitude IS NULL AND longitude IS NULL)
        OR (latitude IS NOT NULL AND longitude IS NOT NULL)
    ),
    CONSTRAINT chk_shop_locations_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
);

CREATE INDEX idx_shop_locations_shop_id
    ON shop_locations (shop_id);

CREATE INDEX idx_shop_locations_shop_status
    ON shop_locations (shop_id, status);

CREATE UNIQUE INDEX uq_shop_locations_single_primary
    ON shop_locations (shop_id)
    WHERE is_primary = TRUE AND status = 'ACTIVE';

CREATE UNIQUE INDEX uq_shop_locations_shop_name_active
    ON shop_locations (shop_id, LOWER(BTRIM(location_name)))
    WHERE status = 'ACTIVE';
