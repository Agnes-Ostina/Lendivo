# Lendivo Relocation Sell-to-Shop API (Issue #14)

## Overview

The Relocation Sell-to-Shop module (`lk.lendivo.relocation`) enables **Relocation Sellers** (`RELOCATION_SELLER`) to submit household items to eligible participating rental shops (`SHOP_OWNER`), exchange photos and additional information, negotiate offers, and — only after explicit shop acceptance — allow the owning Shop Owner to convert an accepted item into a **DRAFT** shop rental catalogue item.

### Shop Assignment & Visibility Model

- **Participating Shops:** Active shops (`shops.status = 'ACTIVE'`) owned by `APPROVED` Shop Owner provider profiles (`provider_profiles.verification_status = 'APPROVED'`).
- **Explicit Assignment:** Sellers select a participating shop (`assignedShopId`) from `GET /api/relocation/participating-shops`.
- **Strict Isolation:** Submissions, seller contact details, collection addresses, and private Silo photo presigned URLs are strictly accessible **only** to the owning seller, the owning Shop Owner of `assignedShopId`, or `ADMIN`. Unrelated sellers and unrelated shops receive `403 RELOCATION_ACCESS_DENIED`.

---

## Status Lifecycle (`RelocationSubmissionStatus`)

Enforced centrally by `RelocationStateMachine`:

| Status | Allowed Next Statuses | Notes |
|---|---|---|
| `SUBMITTED` | `UNDER_REVIEW`, `REJECTED`, `WITHDRAWN` | Initial state on seller submission |
| `UNDER_REVIEW` | `MORE_INFORMATION_REQUIRED`, `OFFER_MADE`, `SHOP_ACCEPTED`, `REJECTED`, `WITHDRAWN` | Assigned shop started review |
| `MORE_INFORMATION_REQUIRED` | `INFORMATION_PROVIDED`, `REJECTED`, `WITHDRAWN` | Shop requested clarification from seller |
| `INFORMATION_PROVIDED` | `UNDER_REVIEW`, `MORE_INFORMATION_REQUIRED`, `OFFER_MADE`, `SHOP_ACCEPTED`, `REJECTED`, `WITHDRAWN` | Seller responded to info request |
| `OFFER_MADE` | `OFFER_ACCEPTED`, `OFFER_DECLINED`, `REJECTED`, `WITHDRAWN` | Shop issued active `PENDING` offer |
| `OFFER_ACCEPTED` | `SHOP_ACCEPTED`, `REJECTED` | Seller accepted offer (does NOT create inventory; withdrawal no longer allowed) |
| `OFFER_DECLINED` | `UNDER_REVIEW`, `OFFER_MADE`, `REJECTED`, `WITHDRAWN` | Seller declined offer; shop may revise or close |
| `SHOP_ACCEPTED` | `COMPLETED` | Explicit shop acquisition confirmation; eligible for authorized inventory conversion |
| `REJECTED` | *(terminal)* | Cannot become inventory |
| `WITHDRAWN` | *(terminal)* | Cannot become inventory |
| `COMPLETED` | *(terminal)* | Converted to linked `DRAFT` shop catalogue item |

### Offer Lifecycle (`RelocationOfferStatus`)
- At most one `PENDING` offer and one `ACCEPTED` offer may exist per submission (enforced via PostgreSQL partial unique indexes and row-level `SELECT ... FOR UPDATE` locking).
- Expired offers (`expiresAt <= now`) are marked `EXPIRED` and rejected (`409 RELOCATION_CONFLICT`) if acceptance is attempted.
- Concurrent seller offer responses are serialized via `FOR UPDATE` locking so an offer can never be accepted twice.

### Inventory Conversion Rules
1. Submission must be in `SHOP_ACCEPTED` status (seller `OFFER_ACCEPTED` alone is rejected with `409`).
2. Must be executed by the owning `SHOP_OWNER` of `assignedShop`.
3. Shop supplies required catalogue rental fields (`rentalRate`, `rentalRateUnit`, `refundableDeposit`, `totalQuantity`, optional `shopLocationId`).
4. Delegates to `RentalItemService.createItem(...)`, creating the item strictly in **`DRAFT`** status (never auto-published to public marketplace).
5. Links `relocation_submissions.converted_rental_item_id` (`UNIQUE`), records `converted_by_user_id` & `converted_at`, prevents duplicate conversions (`409`), and transitions `SHOP_ACCEPTED → COMPLETED`.

---

## Endpoints

### Participating Shops
- `GET /api/relocation/participating-shops` — `RELOCATION_SELLER`, `SHOP_OWNER`, `ADMIN`. Returns active shops owned by approved providers.

### Seller Endpoints (`RELOCATION_SELLER`)
- `POST /api/relocation/submissions` (`201 Created`) — Create submission (`CreateRelocationSubmissionRequest`: `assignedShopId`, `categoryId`, `itemTitle`, `itemDescription`, `brandOrModel`, `itemCondition`, `existingDefects`, `conditionNotes`, `expectedSellingPrice`, `contactName`, `contactPhone`, `preferredContactMethod`, `collectionAddress`, `collectionCity`, `collectionInstructions`, `additionalNotes`). Rejects spoofed `sellerUserId` (`403`).
- `GET /api/relocation/submissions/my?status=` (`200 OK`) — List authenticated seller's own submissions.
- `GET /api/relocation/submissions/{submissionId}` (`200 OK`) — Detail (owning seller, assigned shop owner, or `ADMIN`).
- `PUT /api/relocation/submissions/{submissionId}` (`200 OK`) — Update permitted details while in `SUBMITTED`, `MORE_INFORMATION_REQUIRED`, or `INFORMATION_PROVIDED`.
- `POST /api/relocation/submissions/{submissionId}/images` (`201 Created`, `multipart/form-data`, param `files`) — Upload up to 8 JPEG/PNG/WebP photos to Silo (magic-byte + MIME + size validated; metadata stored in PostgreSQL).
- `GET /api/relocation/submissions/{submissionId}/images` (`200 OK`) — Presigned URLs for authorized viewers only.
- `DELETE /api/relocation/submissions/{submissionId}/images/{imageId}` (`204 No Content`) — Delete image while editable.
- `POST /api/relocation/submissions/{submissionId}/respond-info` (`200 OK`) — `{ "responseMessage": "..." }` (`MORE_INFORMATION_REQUIRED → INFORMATION_PROVIDED`).
- `POST /api/relocation/submissions/{submissionId}/offers/{offerId}/accept` (`200 OK`) — `{ "responseNote": "..." }`.
- `POST /api/relocation/submissions/{submissionId}/offers/{offerId}/decline` (`200 OK`) — `{ "responseNote": "..." }`.
- `POST /api/relocation/submissions/{submissionId}/withdraw` (`200 OK`) — `{ "reason": "..." }`.

### Shop Review & Conversion Endpoints (`SHOP_OWNER`, `ADMIN` unless noted)
- `GET /api/relocation/shop/submissions?shopId=&status=` (`200 OK`) — List submissions assigned to owned shop(s). Querying another owner's `shopId` returns `403`.
- `POST /api/relocation/submissions/{submissionId}/start-review` (`200 OK`) — `{ "reason": "..." }`.
- `POST /api/relocation/submissions/{submissionId}/request-info` (`200 OK`) — `{ "message": "..." }`.
- `POST /api/relocation/submissions/{submissionId}/offers` (`201 Created`) — `{ "offerAmount": 42000.00, "offerNotes": "...", "expiresAt": "2026-12-20T12:00:00Z" }`.
- `POST /api/relocation/submissions/{submissionId}/shop-accept` (`200 OK`) — `{ "reason": "..." }` (explicit shop acceptance).
- `POST /api/relocation/submissions/{submissionId}/reject` (`200 OK`) — `{ "reason": "..." }` (reason mandatory).
- `POST /api/relocation/submissions/{submissionId}/convert-to-inventory` (`201 Created`, `SHOP_OWNER` only) — `ConvertToInventoryRequest` (`rentalRate`, `rentalRateUnit`, `refundableDeposit`, `totalQuantity`, optional `shopLocationId`, `itemName`, `itemDescription`, `conversionNote`). Returns `{ "submission": ..., "createdRentalItem": ... }`.

---

## Error Responses
- `400 VALIDATION_ERROR` — Missing required fields, negative/zero price or offer, invalid shop/category, missing rejection reason, missing catalogue conversion fields.
- `403 RELOCATION_ACCESS_DENIED` — Cross-seller/cross-shop access, wrong role, spoofed `sellerUserId`, unauthorized inventory conversion.
- `404 RELOCATION_SUBMISSION_NOT_FOUND` / `RELOCATION_OFFER_NOT_FOUND` / `RELOCATION_IMAGE_NOT_FOUND`.
- `409 RELOCATION_CONFLICT` — Invalid state transition, expired offer, duplicate pending/accepted offer, withdrawal after offer acceptance, conversion before `SHOP_ACCEPTED`, or duplicate conversion.
