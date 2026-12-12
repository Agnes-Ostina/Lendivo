# Lendivo Date-Based Availability & Rental Reservation Architecture (Issue #10)

## Overview

The reservation module (`lk.lendivo.reservation`) provides date-based availability calculation, concurrency-safe rental reservation creation, a strict 6-stage operational status workflow, cancellation enforcement, and immutable status history across both **Rental Shops** and **Individual Lenders**.

> **Scope note:** Payment gateway integration, refund processing, automated late fees, pickup/return photo verification, and damage settlement calculations are intentionally excluded from Issue #10. Manual advance payment confirmation and the `QUALITY_TEST` / `FINAL_SETTLEMENT` statuses establish the workflow foundation for future releases.

---

## Database Schema (`V5__create_reservations.sql`)

| Table | Purpose | Key Constraints |
|---|---|---|
| `reservations` | Reservation header (reference, customer, provider owner, date range, status, totals, cancellation metadata) | Unique `reservation_reference` (`LND-YYYYMMDD-XXXXXXXX`), `end_date > start_date`, `rental_days > 0`, `total_rental_amount > 0`, `total_deposit_amount >= 0`, shop consistency `CHECK` |
| `reservation_items` | Line items with immutable rate & deposit snapshots | Unique `(reservation_id, rental_item_id)`, `quantity > 0`, snapshot prices so catalogue edits never alter past reservations |
| `reservation_status_history` | Complete audit trail of every status transition | Records `previous_status`, `new_status`, `changed_by_user_id`, `note`, `changed_at` |

`rental_items.total_quantity` remains the single source of truth for rentable inventory.

---

## Date-Range Convention & Availability Formula

All availability and reservation queries use **half-open date intervals**:

`[startDate, endDate)` — `startDate` is inclusive, `endDate` is exclusive.

- Example: Reservation A (`2027-01-10` to `2027-01-13`) and Reservation B (`2027-01-13` to `2027-01-15`) are **adjacent and do not overlap**.
- Overlap condition: `existing.start_date < requestedEndDate AND existing.end_date > requestedStartDate`.
- Inventory-consuming statuses (centralized in `ReservationStatus.INVENTORY_CONSUMING_STATUSES`): `RESERVED`, `ADVANCE_PAID`, `RENTED`.
- Non-consuming statuses (inventory released): `RETURNED`, `QUALITY_TEST`, `FINAL_SETTLEMENT`, `CANCELLED`.
- Formula: `availableQuantity = max(0, totalQuantity - reservedQuantity)`.

---

## Concurrency Protection (Preventing Double Bookings)

Checking availability before inserting is unsafe under concurrent requests. `ReservationService#createReservation` guarantees zero overselling inside a single `@Transactional` PostgreSQL boundary:

1. Requested `rentalItemId`s are validated for uniqueness and **sorted in ascending UUID order** (deterministic lock ordering eliminates circular deadlocks on multi-item bookings).
2. For each item in sorted order, `RentalItemRepository#findByIdForUpdate` acquires a PostgreSQL row-level pessimistic write lock (`SELECT ... FROM rental_items WHERE id = ? FOR UPDATE`). Locking the parent `rental_items` row serializes concurrent booking attempts even when zero overlapping reservation rows exist yet (avoiding phantom-read races).
3. Inside the lock, the service re-verifies listing eligibility (`PUBLISHED`, active category/shop/branch, `APPROVED` provider, `ACTIVE` account) and recalculates overlapping `SUM(ri.quantity)`.
4. If `availableQuantity < requestedQuantity`, the service throws `InsufficientAvailabilityException` (`409 INSUFFICIENT_AVAILABILITY`) and rolls back cleanly.
5. Otherwise, authoritative totals are calculated from database rates, persisted with snapshots and initial `RESERVED` history, and committed — allowing the next waiting transaction to see the newly committed quantity immediately under PostgreSQL `READ COMMITTED` isolation.

---

## Reservation Status Workflow & Cancellation Rules

### Operational Workflow

`RESERVED → ADVANCE_PAID → RENTED → RETURNED → QUALITY_TEST → FINAL_SETTLEMENT`

- Transitions are strictly sequential and enforced server-side in `ReservationStatus#canTransitionOperationallyTo`.
- Only the owning provider (or `ADMIN`) may execute `PATCH /api/reservations/{reservationId}/status`. Customers receive `403 ACCESS_DENIED`.
- Invalid or skipped transitions (e.g., `RESERVED → RENTED` without advance confirmation) return `409 INVALID_RESERVATION_TRANSITION`.

### Cancellation Rules

- Eligible statuses: `RESERVED` and `ADVANCE_PAID` (before handover).
- `RENTED`, `RETURNED`, `QUALITY_TEST`, `FINAL_SETTLEMENT`, and already `CANCELLED` reservations cannot be cancelled (`409 INVALID_RESERVATION_TRANSITION`).
- Authorized actors: owning customer, owning provider, or `ADMIN`.
- Cancelling transitions status to `CANCELLED`, records `cancelled_at`, `cancellation_reason`, and a `reservation_status_history` entry, and immediately releases inventory.

---

## REST API Endpoints

| Method | Path | Access | Description |
|---|---|---|---|
| `GET` | `/api/rental-items/{itemId}/availability?startDate=YYYY-MM-DD&endDate=YYYY-MM-DD&quantity=1` | Public | Checks availability and returns authoritative price/deposit estimates |
| `POST` | `/api/reservations` | `CUSTOMER` | Creates a concurrency-safe reservation (`201 Created` or `409 INSUFFICIENT_AVAILABILITY`) |
| `GET` | `/api/reservations/my?status=&page=0&size=10` | `CUSTOMER` | Paginated list of the authenticated customer's reservations |
| `GET` | `/api/provider/reservations?status=&page=0&size=10` | `SHOP_OWNER`, `INDIVIDUAL_LENDER`, `ADMIN` | Paginated list of reservations for the provider's listings (`ADMIN` sees all) |
| `GET` | `/api/reservations/{reservationId}` | Owner customer, owner provider, or `ADMIN` | Full reservation detail including line items and status history |
| `POST` | `/api/reservations/{reservationId}/cancel` | Owner customer, owner provider, or `ADMIN` | Cancels an eligible reservation (`RESERVED` / `ADVANCE_PAID`) |
| `PATCH` | `/api/reservations/{reservationId}/status` | Owner provider or `ADMIN` | Advances reservation to the next valid operational status |

### Example: Create Reservation (`POST /api/reservations`)

```json
{
  "items": [
    {
      "rentalItemId": "11111111-1111-1111-1111-111111111111",
      "quantity": 2
    }
  ],
  "startDate": "2027-01-10",
  "endDate": "2027-01-13",
  "notes": "Morning pickup requested"
}
```

---

## Testing

- **Backend (PostgreSQL + concurrency tests):** Run `.\mvnw.cmd -B clean verify` from `backend/`. Executes `RentalReservationIntegrationTests`, including a 6-thread concurrent reservation test against real PostgreSQL confirming strictly 2 confirmed bookings and 4 `InsufficientAvailabilityException` conflicts for a 2-unit item.
- **Frontend:** Run `npm test` from `frontend/`. Executes `reservations.test.tsx` covering availability checks, invalid dates, booking confirmation, duplicate-submit protection, customer cancellations, provider transitions, and role guards.
