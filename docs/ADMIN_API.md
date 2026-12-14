# Lendivo Admin Dashboard & Platform Management API (Issue #15)

All endpoints in this document live under `/api/admin/**` and are strictly restricted to authenticated users with the `ADMIN` role (`@PreAuthorize("hasRole('ADMIN')")` plus Spring Security URL authorization).

## Security & Audit Guarantees

- **Unauthenticated requests:** Return `401 Unauthorized` (`AUTHENTICATION_REQUIRED`, `INVALID_TOKEN`, or `TOKEN_EXPIRED`).
- **Non-admin authenticated requests:** (`CUSTOMER`, `SHOP_OWNER`, `INDIVIDUAL_LENDER`, `RELOCATION_SELLER`) return `403 Forbidden` (`ACCESS_DENIED`).
- **Actor integrity:** The acting administrator is always resolved server-side from the validated JWT `AuthenticatedUserPrincipal`. Client payloads can never supply or override the acting admin identity.
- **No destructive hard deletes:** Accounts, provider profiles, rental listings, reservations, and payment transactions are never hard-deleted via admin endpoints. Disabling a user immediately blocks login and protected API access while preserving all historical records.
- **Immutable Audit Trail:** Every sensitive administrative state change (`ACCOUNT_DISABLED`, `ACCOUNT_REACTIVATED`, `PROVIDER_APPROVED`, `PROVIDER_REJECTED`, `LISTING_DEACTIVATED`, `LISTING_REACTIVATED`) is atomically persisted in `admin_audit_logs`.
- **Financial & Secret Safety:** Admin endpoints never expose `password_hash`, JWT secrets, or PayHere merchant secrets, and payment endpoints are strictly read-only.

---

## 1. Operational Dashboard Summary

### `GET /api/admin/dashboard/summary`
Returns live platform counts across users, providers, listings, reservations, payment transactions, and the 10 most recent administrative audit log entries.

**Response (`200 OK`):**
```json
{
  "totalUsers": 18,
  "activeUsers": 16,
  "disabledUsers": 2,
  "usersByRole": {
    "CUSTOMER": 8,
    "SHOP_OWNER": 4,
    "INDIVIDUAL_LENDER": 3,
    "RELOCATION_SELLER": 2,
    "ADMIN": 1
  },
  "totalProviders": 9,
  "pendingProviders": 3,
  "approvedProviders": 4,
  "rejectedProviders": 1,
  "notRequiredProviders": 1,
  "totalListings": 24,
  "publishedListings": 17,
  "draftListings": 3,
  "unpublishedListings": 2,
  "deactivatedListings": 2,
  "totalReservations": 11,
  "reservationsByStatus": {
    "RESERVED": 4,
    "ADVANCE_PAID": 3,
    "FINAL_SETTLEMENT": 4
  },
  "totalPaymentTransactions": 9,
  "paymentsByStatus": {
    "SUCCEEDED": 6,
    "PENDING": 2,
    "FAILED": 1
  },
  "recentAuditLogs": []
}
```

---

## 2. User Management

### `GET /api/admin/users`
Search and paginate platform accounts.

**Query Parameters:**
| Parameter | Type | Description |
|---|---|---|
| `search` | string | Case-insensitive partial match on full name or email |
| `role` | enum | `CUSTOMER`, `SHOP_OWNER`, `INDIVIDUAL_LENDER`, `RELOCATION_SELLER`, `ADMIN` |
| `status` | string | `ACTIVE` or `DISABLED` |
| `page` | integer | Zero-based page index (default `0`) |
| `size` | integer | Page size (default `20`, max `100`) |

### `GET /api/admin/users/{userId}`
Returns full safe user details including assigned roles, linked provider profiles, historical reservation count, and historical payment transaction count. Never exposes `passwordHash`.

### `PATCH /api/admin/users/{userId}/status`
Disable or reactivate a user account.

**Request Body:**
```json
{
  "targetStatus": "DISABLED",
  "reason": "Repeated policy violations"
}
```

**Rules:**
- `targetStatus` must be `ACTIVE` or `DISABLED`.
- `reason` is **required** when disabling an account.
- An administrator cannot disable their own active account (`409 ADMIN_CONFLICT`).
- Attempting a redundant transition (`ACTIVE -> ACTIVE` or `DISABLED -> DISABLED`) returns `409 ADMIN_CONFLICT`.
- Records `ACCOUNT_DISABLED` or `ACCOUNT_REACTIVATED` in `admin_audit_logs`.

---

## 3. Provider Verification & Onboarding Review

### `GET /api/admin/providers`
Search and filter provider profiles.

**Query Parameters:**
| Parameter | Type | Description |
|---|---|---|
| `search` | string | Partial match on display name, owner name, owner email, or city |
| `providerType` | enum | `SHOP_OWNER`, `INDIVIDUAL_LENDER`, `RELOCATION_SELLER` |
| `verificationStatus` | enum | `PENDING`, `APPROVED`, `REJECTED`, `NOT_REQUIRED` |
| `page`, `size` | integer | Pagination controls |

### `GET /api/admin/providers/{providerProfileId}`
Returns complete provider review details including NIC number, contact details, shop count, verification status, reviewability flag, verification note, and last reviewer metadata.

### `POST /api/admin/providers/{providerProfileId}/approve`
Approves a `PENDING` `SHOP_OWNER` or `INDIVIDUAL_LENDER` provider profile.

**Request Body (optional):**
```json
{
  "reason": "Verified business registration and NIC."
}
```

**Rules:**
- Rejects `RELOCATION_SELLER` (`NOT_REQUIRED`) or already-processed profiles (`APPROVED` / `REJECTED`) with `409 ADMIN_CONFLICT`.
- Records `PROVIDER_APPROVED` in `admin_audit_logs`.

### `POST /api/admin/providers/{providerProfileId}/reject`
Rejects a `PENDING` `SHOP_OWNER` or `INDIVIDUAL_LENDER` provider profile.

**Request Body:**
```json
{
  "reason": "Submitted business contact details could not be verified."
}
```

**Rules:**
- `reason` is **required** (`400 VALIDATION_ERROR` if blank).
- Rejects `NOT_REQUIRED` or non-`PENDING` profiles with `409 ADMIN_CONFLICT`.
- Records `PROVIDER_REJECTED` in `admin_audit_logs`.

---

## 4. Listing Moderation

### `GET /api/admin/listings`
Search and filter rental listings across all shops and individual lenders.

**Query Parameters:** `search`, `categoryId`, `status` (`DRAFT`, `PUBLISHED`, `UNPUBLISHED`, `DEACTIVATED`), `page`, `size`.

### `GET /api/admin/listings/{listingId}`
Returns listing details, baseline condition, Silo image metadata/access URLs, and moderation history.

### `POST /api/admin/listings/{listingId}/deactivate`
Deactivates an offending or non-compliant rental listing.

**Request Body:**
```json
{
  "reason": "Prohibited item description"
}
```

**Effects:**
- Transitions `listing_status` to `DEACTIVATED`.
- Immediately hides the item from public marketplace search and availability checks.
- Prevents the owning provider from publishing or unpublishing the listing via `/api/catalogue/items/{id}/publish|unpublish` (`409`).
- Preserves existing historical reservations and payment records.
- Records `LISTING_DEACTIVATED` in `admin_audit_logs`.

### `POST /api/admin/listings/{listingId}/reactivate`
Reactivates a `DEACTIVATED` listing.

**Request Body (optional):**
```json
{
  "reason": "Listing updated to comply with marketplace standards."
}
```

**Effects:**
- Transitions `listing_status` from `DEACTIVATED` to `UNPUBLISHED` (never jumps directly to `PUBLISHED`, so provider approval and catalogue validation rules remain enforced).
- Records `LISTING_REACTIVATED` in `admin_audit_logs`.

---

## 5. Reservations Overview (Read-Only)

### `GET /api/admin/reservations`
Paginated platform-wide reservation overview.

**Query Parameters:** `search` (reference, customer, or provider), `status`, `fromDate` (`YYYY-MM-DD`), `toDate` (`YYYY-MM-DD`), `page`, `size`.

### `GET /api/admin/reservations/{reservationId}`
Returns full read-only `ReservationDetail` including line items and status transition history.

---

## 6. Payment Transactions Overview (Read-Only)

### `GET /api/admin/payments`
Paginated platform-wide payment transaction overview.

**Query Parameters:** `search` (internal reference, external gateway reference, reservation reference, customer, or provider), `status`, `paymentMethod` (`PAYHERE_ONLINE`, `PAY_AT_SHOP`), `fromDate` (`YYYY-MM-DD`), `toDate` (`YYYY-MM-DD`), `page`, `size`.

### `GET /api/admin/payments/{paymentId}`
Returns full read-only `PaymentTransaction` details (attempts, physical shop confirmation, and safe gateway callback metadata). No gateway secrets are returned and no modification/refund actions exist.

---

## 7. Administrative Audit Logs

### `GET /api/admin/audit-logs`
Paginated, reverse-chronological administrative audit trail.

**Query Parameters:**
| Parameter | Type | Description |
|---|---|---|
| `actionType` | enum | `ACCOUNT_DISABLED`, `ACCOUNT_REACTIVATED`, `PROVIDER_APPROVED`, `PROVIDER_REJECTED`, `LISTING_DEACTIVATED`, `LISTING_REACTIVATED` |
| `targetEntityType` | enum | `USER`, `PROVIDER_PROFILE`, `RENTAL_ITEM` |
| `fromDate` | date | Inclusive UTC start date (`YYYY-MM-DD`) |
| `toDate` | date | Inclusive UTC end date (`YYYY-MM-DD`) |
| `page`, `size` | integer | Pagination controls |
