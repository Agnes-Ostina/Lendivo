# Lendivo Rental Item Catalogue & Provider Inventory API (Issue #8)

## Overview

The catalogue module (`lk.lendivo.catalogue`) enables approved **Shop Owners** (`SHOP_OWNER`) and **Individual Lenders** (`INDIVIDUAL_LENDER`) to create, manage, publish, and unpublish rental item listings, document pre-rental item conditions, and upload item photos to PGSTY Silo S3-compatible object storage (`lk.lendivo.storage`).

> **Scope note:** This module manages static inventory listings, pricing, total quantity, baseline condition notes, and private item images. Date-wise booking availability, reservations, payments, deposit processing, and public marketplace search are intentionally out of scope for Issue #8.

---

## Database Schema (`V4__create_rental_catalogue.sql`)

| Table | Purpose | Key Constraints |
|---|---|---|
| `item_categories` | Seeded rental item categories | Unique normalized name (`LOWER(BTRIM(name))`), `active` boolean flag; seeded with 8 marketplace categories |
| `rental_items` | Rental item listings | Mutually exclusive ownership `CHECK` (`SHOP` with `shop_id` OR `INDIVIDUAL_LENDER` with `provider_profile_id`), `rental_rate > 0`, `refundable_deposit >= 0`, `total_quantity > 0`, `rental_rate_unit IN ('HOURLY','DAILY','WEEKLY')`, `listing_status IN ('DRAFT','PUBLISHED','UNPUBLISHED','DEACTIVATED')` (`DEACTIVATED` added in `V10` for admin moderation) |
| `rental_item_images` | Private image metadata (no binary blobs in PostgreSQL) | Unique `object_key`, allowed MIME `CHECK` (`image/jpeg`, `image/png`, `image/webp`), `file_size > 0`, `ON DELETE CASCADE` to `rental_items` |
| `rental_item_conditions` | Structured item condition records (`BASELINE`, extensible to `PICKUP` / `RETURN`) | Partial unique index enforcing at most one `BASELINE` record per item, `ON DELETE CASCADE` to `rental_items` |

### Ownership Exclusivity

A `rental_items` row belongs to **exactly one** owner:
- **`SHOP`**: `shop_id IS NOT NULL`, `provider_profile_id IS NULL`, optional `shop_location_id` referencing an active branch of the same shop.
- **`INDIVIDUAL_LENDER`**: `provider_profile_id IS NOT NULL`, `shop_id IS NULL`, `shop_location_id IS NULL` (location summary derived from the provider's city & district).

---

## REST API Endpoints

All endpoints require a valid `Authorization: Bearer <accessToken>` header.

### Categories

| Method | Path | Allowed Roles | Description |
|---|---|---|---|
| `GET` | `/api/catalogue/categories` | Any authenticated user | Lists active rental item categories ordered by name |

### Rental Items

| Method | Path | Allowed Roles | Description |
|---|---|---|---|
| `POST` | `/api/catalogue/items` | `SHOP_OWNER`, `INDIVIDUAL_LENDER` | Creates a new rental item in `DRAFT` status (with optional baseline condition) |
| `GET` | `/api/catalogue/items` | `SHOP_OWNER`, `INDIVIDUAL_LENDER`, `ADMIN` | Lists items owned by the authenticated provider (`ADMIN` sees all items) |
| `GET` | `/api/catalogue/items/{itemId}` | `SHOP_OWNER`, `INDIVIDUAL_LENDER`, `ADMIN` | Retrieves a single item (owner or `ADMIN` only) |
| `PUT` | `/api/catalogue/items/{itemId}` | `SHOP_OWNER`, `INDIVIDUAL_LENDER` | Updates item details and optional baseline condition (owner only) |
| `PUT` | `/api/catalogue/items/{itemId}/condition` | `SHOP_OWNER`, `INDIVIDUAL_LENDER` | Creates or updates the item's `BASELINE` pre-rental condition record (owner only) |
| `PATCH` | `/api/catalogue/items/{itemId}/publish` | `SHOP_OWNER`, `INDIVIDUAL_LENDER` | Transitions item to `PUBLISHED`; enforces `ProviderEligibilityService` (`APPROVED` status) and active shop/category checks |
| `PATCH` | `/api/catalogue/items/{itemId}/unpublish` | `SHOP_OWNER`, `INDIVIDUAL_LENDER`, `ADMIN` | Transitions item to `UNPUBLISHED` (owner or `ADMIN` oversight) |

### Item Images (Silo S3 Integration)

| Method | Path | Allowed Roles | Description |
|---|---|---|---|
| `POST` | `/api/catalogue/items/{itemId}/images` | `SHOP_OWNER`, `INDIVIDUAL_LENDER` | Uploads 1 or more images (`multipart/form-data`, part name `files`) to Silo and persists metadata |
| `GET` | `/api/catalogue/items/{itemId}/images` | `SHOP_OWNER`, `INDIVIDUAL_LENDER`, `ADMIN` | Lists image metadata with short-lived presigned GET `accessUrl`s (owner or `ADMIN`) |
| `DELETE` | `/api/catalogue/items/{itemId}/images/{imageId}` | `SHOP_OWNER`, `INDIVIDUAL_LENDER` | Deletes image metadata from PostgreSQL and removes the object from Silo (owner only) |

---

## Authorization & Security Rules

1. **Identity from JWT only:** Owner user IDs are derived exclusively from `AuthenticatedUserPrincipal`. Any spoofed `providerProfileId` or cross-provider `shopId` is rejected with `403 RENTAL_ITEM_ACCESS_DENIED`.
2. **Approval enforcement:** Unapproved (`PENDING` / `REJECTED`) providers cannot publish listings (`403 PROVIDER_NOT_APPROVED`).
3. **Role boundaries:** `CUSTOMER` and `RELOCATION_SELLER` accounts are denied access to `/api/catalogue/items/**` (`403 ACCESS_DENIED`). `ADMIN` accounts have read + unpublish oversight only and cannot create/edit/publish items or upload/delete images.
4. **Private object storage:**
   - Bucket remains private (`lendivo-uploads`); credentials (`MINIO_ROOT_USER` / `MINIO_ROOT_PASSWORD`) are never exposed to the frontend or API responses.
   - Server validates allowed MIME types (`image/jpeg`, `image/png`, `image/webp`), verifies actual binary magic bytes (preventing MIME spoofing), enforces max size (`5 MB` per image) and max count (`8` images per item).
   - Server generates unpredictable keys (`rental-items/{itemId}/{uuid}.{ext}`), never trusting user-supplied paths or filenames.
   - Uploaded objects are automatically cleaned up if PostgreSQL persistence fails.
   - Authorized reads return short-lived SigV4 presigned GET URLs (`S3_PRESIGNED_EXPIRATION_SECONDS`, default 15 minutes).

---

## Environment Configuration

The storage integration reuses the existing root `.env` variables configured for PGSTY Silo:

| Variable | Default | Purpose |
|---|---|---|
| `MINIO_ENDPOINT` | `http://localhost:9000` | Silo S3 API endpoint |
| `MINIO_BUCKET` | `lendivo-uploads` | Private object storage bucket |
| `MINIO_ROOT_USER` | *(required in `.env`)* | S3 access key (backend only) |
| `MINIO_ROOT_PASSWORD` | *(required in `.env`)* | S3 secret key (backend only) |
| `S3_REGION` | `us-east-1` | AWS SDK v2 signing region for S3-compatible Silo |
| `S3_PRESIGNED_EXPIRATION_SECONDS` | `900` | Presigned GET URL lifetime in seconds |
| `MAX_IMAGE_SIZE_BYTES` | `5242880` | Max single image upload size (5 MB) |

---

## Common Error Codes

| HTTP Status | Code | Meaning |
|---|---|---|
| `400` | `VALIDATION_ERROR` | Invalid pricing, quantity, required fields, file type/magic bytes, or image limit |
| `400` | `INVALID_CATEGORY` | Selected category does not exist or is inactive |
| `401` | `AUTHENTICATION_REQUIRED` / `TOKEN_EXPIRED` | Missing, invalid, or expired JWT |
| `403` | `PROVIDER_NOT_APPROVED` | Provider profile is not yet approved to publish listings |
| `403` | `RENTAL_ITEM_ACCESS_DENIED` | Attempt to access or mutate another provider's shop/item, or inactive account |
| `403` | `ACCESS_DENIED` | Role lacks permission for the requested endpoint |
| `404` | `RENTAL_ITEM_NOT_FOUND` / `RENTAL_ITEM_IMAGE_NOT_FOUND` | Item or image record not found |
| `413` | `FILE_TOO_LARGE` | Multipart payload exceeds server upload size limit |
| `502` | `STORAGE_ERROR` | Silo object storage operation failed |
