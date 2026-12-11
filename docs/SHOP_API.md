# Lendivo – Rental Shop Management & Shop Locations API

Implemented in modular monolith package `lk.lendivo.shop` and backed by Flyway migration `V3__create_shops_and_locations.sql`.

## Database Relationships

- `shops.provider_profile_id` → `provider_profiles.id` (`ON DELETE RESTRICT`)
  - Only `SHOP_OWNER` provider profiles with `verification_status = 'APPROVED'` can create/update shops.
  - Partial unique index `uq_shops_provider_name_active` prevents duplicate active shop names for the same provider.
- `shop_locations.shop_id` → `shops.id` (`ON DELETE RESTRICT`)
  - Supports multiple branches per shop.
  - `CHECK` constraints enforce latitude in `[-90, 90]`, longitude in `[-180, 180]`, and paired coordinates (both provided or both null).
  - Partial unique index `uq_shop_locations_single_primary` enforces at most one active primary location per shop.
  - Partial unique index `uq_shop_locations_shop_name_active` prevents duplicate active branch names within a shop.

## REST Endpoints

All endpoints require a valid Bearer JWT. Ownership is derived strictly from `AuthenticatedUserPrincipal`.

### Shop Endpoints

| Method & Path | Roles | Description |
|---|---|---|
| `POST /api/shops` | `SHOP_OWNER` (active & `APPROVED` profile) | Create a rental shop (`201 Created`). |
| `GET /api/shops` | `SHOP_OWNER`, `ADMIN` | List own shops (`SHOP_OWNER`) or all platform shops (`ADMIN`). |
| `GET /api/shops/{shopId}` | `SHOP_OWNER` (owner only), `ADMIN` | Retrieve a specific shop (`200 OK`, `403` for another owner, `404` if missing). |
| `PUT /api/shops/{shopId}` | `SHOP_OWNER` (active, `APPROVED`, owner only) | Update an active shop's details (`200 OK`). |
| `PATCH /api/shops/{shopId}/deactivate` | `SHOP_OWNER` (owner), `ADMIN` | Mark a shop `INACTIVE` while preserving historical records (`200 OK`). |

### Shop Location Endpoints

| Method & Path | Roles | Description |
|---|---|---|
| `POST /api/shops/{shopId}/locations` | `SHOP_OWNER` (active, `APPROVED`, owner only) | Add a physical location/branch to an active shop (`201 Created`). |
| `GET /api/shops/{shopId}/locations` | `SHOP_OWNER` (owner), `ADMIN` | List locations for a shop (`200 OK`). |
| `GET /api/shops/{shopId}/locations/{locationId}` | `SHOP_OWNER` (owner), `ADMIN` | Retrieve a specific shop location (`200 OK`). |
| `PUT /api/shops/{shopId}/locations/{locationId}` | `SHOP_OWNER` (active, `APPROVED`, owner only) | Update an active location (`200 OK`). |
| `PATCH /api/shops/{shopId}/locations/{locationId}/deactivate` | `SHOP_OWNER` (owner), `ADMIN` | Mark a location `INACTIVE` and clear its primary flag (`200 OK`). |

## Example Payloads

### Create Shop (`POST /api/shops`)
```json
{
  "name": "Colombo Gear Hub",
  "description": "Cameras, lighting, and camping rentals.",
  "contactPhone": "+94 11 234 5678",
  "contactEmail": "hello@gearhub.lk",
  "rentalTerms": "Valid NIC and refundable deposit required."
}
```

### Add Shop Location (`POST /api/shops/{shopId}/locations`)
```json
{
  "locationName": "Main Colombo Branch",
  "addressLine": "105 Galle Road",
  "city": "Colombo",
  "district": "Colombo",
  "latitude": 6.927079,
  "longitude": 79.861244,
  "contactPhone": "+94 11 299 8877",
  "operatingHours": "Mon-Sat 08:30-18:00",
  "primaryLocation": true
}
```

## Validation Rules
- `name`, `contactPhone` required on shop; `contactEmail` validated when provided; `description` <= 2000 chars, `rentalTerms` <= 4000 chars.
- `locationName`, `addressLine`, `city`, `district`, `operatingHours` required on location.
- `latitude` (`-90`..`90`) and `longitude` (`-180`..`180`) are optional but must be provided as a pair.
- `operatingHours` must specify a valid schedule such as `Mon-Sat 08:30-18:00`, `Daily 9:00 AM - 6:00 PM`, or `24/7`.
- `CUSTOMER`, `INDIVIDUAL_LENDER`, `RELOCATION_SELLER`, unapproved `SHOP_OWNER`, and inactive accounts are rejected with `403`.
