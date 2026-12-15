# Lendivo Marketplace Discovery & Provider Comparison API (Issue #9)

## Overview

The public marketplace discovery module (`lk.lendivo.marketplace`) allows guests and signed-in customers to search, filter, sort, paginate, and compare eligible published rental listings across both **Rental Shops** (`SHOP`) and **Individual Lenders** (`INDIVIDUAL_LENDER`) in a single unified experience.

---

## Public Visibility Rules

Every query in `GET /api/marketplace/items` and `GET /api/marketplace/items/{itemId}` enforces identical visibility predicates at the database/service layer. A rental item is publicly visible **only when ALL** conditions hold:

1. `listing_status = 'PUBLISHED'` (excludes `DRAFT`, `UNPUBLISHED`, and admin-`DEACTIVATED` items).
2. `item_categories.active = TRUE`.
3. For **`SHOP`** items:
   - `shops.status = 'ACTIVE'`
   - `shop_locations.status = 'ACTIVE'` (when a branch is assigned)
   - `provider_profiles.verification_status = 'APPROVED'`
   - `users.account_status = 'ACTIVE'`
4. For **`INDIVIDUAL_LENDER`** items:
   - `provider_profiles.verification_status = 'APPROVED'`
   - `users.account_status = 'ACTIVE'`

Attempting to fetch a draft, unpublished, inactive-provider, or unapproved item via `GET /api/marketplace/items/{itemId}` always returns `404 MARKETPLACE_ITEM_NOT_FOUND`.

Private provider and account data (`nicNumber`, personal street `addressLine`, user `email`, `passwordHash`, and internal S3 `objectKey`s) are never returned by public endpoints. Item photos are served exclusively through short-lived SigV4 presigned URLs from PGSTY Silo.

---

## REST API Endpoints

All endpoints below are public `GET` endpoints permitted in `SecurityConfig` (`/api/marketplace/**`).

### 1. List Public Categories

`GET /api/marketplace/categories`

Returns active rental item categories ordered alphabetically for filter controls.

### 2. Search & Filter Rental Listings

`GET /api/marketplace/items`

#### Query Parameters

| Parameter | Type | Default | Constraints / Notes |
|---|---|---|---|
| `q` | string | *(none)* | Case-insensitive partial keyword match on item `name` and `description` (max 120 chars) |
| `categoryId` | integer | *(none)* | Positive category ID |
| `providerType` | string | `ALL` | `ALL`, `SHOP` (or `SHOP_OWNER`), or `INDIVIDUAL_LENDER` |
| `location` | string | *(none)* | Case-insensitive partial match against shop branch city/district/name (or shop provider city/district fallback) and individual lender city/district (max 100 chars) |
| `minPrice` | decimal | *(none)* | Minimum `rental_rate` (`>= 0`) |
| `maxPrice` | decimal | *(none)* | Maximum `rental_rate` (`>= 0`, must be `>= minPrice` when both are provided) |
| `sort` | string | `NEWEST` | `NEWEST` (`createdAt DESC`), `PRICE_ASC` (`rentalRate ASC`), `PRICE_DESC` (`rentalRate DESC`) |
| `page` | integer | `0` | Zero-based page index (`>= 0`) |
| `size` | integer | `12` | Page size between `1` and `50` |

Invalid parameter values return `400 Bad Request` with `code: "VALIDATION_ERROR"` and per-parameter `fieldErrors`.

#### Pagination Response Format

```json
{
  "items": [
    {
      "id": "uuid",
      "name": "Sony A7 IV Camera",
      "shortDescription": "...",
      "categoryId": 1,
      "categoryName": "Cameras & Photography",
      "rentalRate": 9500.00,
      "rentalRateUnit": "DAILY",
      "refundableDeposit": 25000.00,
      "listedQuantity": 3,
      "itemLocation": "Colombo 03 Hub (Colombo)",
      "primaryImageUrl": "https://...",
      "imageCount": 2,
      "provider": {
        "providerType": "SHOP",
        "displayName": "Colombo Pro Gear",
        "city": "Colombo",
        "district": "Colombo",
        "locationLabel": "Colombo",
        "verified": true
      },
      "conditionSummary": {
        "hasConditionNotes": true,
        "preExistingDamage": "Minor tripod scuff.",
        "wearAndTear": null,
        "missingAccessories": null,
        "specialNotes": null
      },
      "createdAt": "2026-12-11T10:00:00Z"
    }
  ],
  "page": 0,
  "size": 12,
  "totalElements": 1,
  "totalPages": 1,
  "hasNext": false,
  "hasPrevious": false
}
```

### 3. Get Public Rental Item Details

`GET /api/marketplace/items/{itemId}`

Returns full item details including complete description, all item images (with presigned `accessUrl`s), baseline pre-rental condition notes, public provider/shop details (display name, type, location, branch name, operating hours, shop rental terms, verified status), and `availabilityNote`.

---

## Supported vs Future / Excluded Functionality

- **Supported now:** Multi-vendor keyword search, category filter, provider-type filter, city/district location filter, min/max price range filter, newest/price sorting, server-side pagination, side-by-side listing comparison (up to 3 listings), full item details with image gallery & baseline condition notes.
- **Intentionally excluded (future issues):**
  - **Date-wise availability filtering & booking reservations:** No booking/reservation service exists yet. Listed quantity is explicitly presented as total provider inventory rather than guaranteed date-wise availability.
  - **Distance sorting:** Individual lender profiles currently store city/district text rather than GPS coordinates, and shop coordinates are optional. Distance sorting is intentionally omitted rather than fabricating inaccurate distances from text addresses.
  - **Provider ratings & reviews:** Omitted until genuine post-rental review workflows are implemented.

---

## Testing the Marketplace APIs

- **Backend integration tests:** Run `.\mvnw.cmd -B clean verify` from `backend/` (executes `MarketplaceDiscoveryIntegrationTests` covering search, filters, sorting, pagination, visibility rules, public item detail, private-field redaction, and invalid query parameter validation).
- **Frontend tests:** Run `npm test` from `frontend/` (executes `marketplaceDiscovery.test.tsx`).
- **Manual curl check (with backend running on `http://localhost:8080`):**
  ```bash
  curl "http://localhost:8080/api/marketplace/categories"
  curl "http://localhost:8080/api/marketplace/items?q=camera&providerType=ALL&sort=PRICE_ASC&page=0&size=12"
  ```
