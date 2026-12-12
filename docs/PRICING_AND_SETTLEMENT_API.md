# Lendivo Provider Pricing Rules & Rental Settlement API (Issue #12)

## Overview

The pricing and settlement module (`lk.lendivo.pricing`) lets providers configure structured rental pricing rules, captures immutable reservation charge breakdowns at booking time, calculates overdue late return fees deterministically, records manual provider-reviewed damage deductions linked to Issue #11 condition inspections, and computes final refundable or additional due settlement balances using `BigDecimal` (`NUMERIC(12, 2)`, `RoundingMode.HALF_UP`).

> **Scope note:** Real payment gateway integration, money transfers, and AI damage detection are intentionally excluded from Issue #12.

---

## Database Schema (`V7__create_pricing_and_settlements.sql`)

| Table | Purpose | Key Constraints |
|---|---|---|
| `provider_pricing_rules` | Provider/shop rental pricing configuration (rate/unit, min duration, advance type/value, deposit, late fee/unit, additional charge, active flag, effective dates) | `NUMERIC(12, 2)` money columns, `rental_rate > 0`, `min_rental_duration >= 1`, percentage `<= 100`, non-negative fees/deposits |
| `reservation_charge_breakdowns` | Immutable 1:1 charge snapshot captured when a reservation is created | `UNIQUE (reservation_id)`; ensures future provider rule updates never alter existing reservations |
| `rental_settlements` | 1:1 settlement summary linked to a reservation (`DRAFT` → `FINALIZED`) | Tracks original rental, advance, pickup balance, deposit, additional charges, late fees, damage deductions, paid amount, deposit deducted, final refund, and final additional due |
| `settlement_line_items` | Traceable itemized charges & deductions (`ADDITIONAL_CHARGE`, `LATE_FEE`, `DAMAGE_DEDUCTION`) | Links optional `rental_item_id` & `inspection_id`, records `recorded_by_user_id` & `recorded_at` |

---

## Explicit Calculation Policies

### 1. Rental Duration & Charge Breakdown (`RentalPricingCalculator`)
- **Partial periods:** Ceiling rounding to the next whole billing unit (`HOURLY`, `DAILY`, `WEEKLY`), enforced `>= minRentalDuration`.
- **Advance payment:** `PERCENTAGE` (`rentalSubtotal * pct / 100`, `HALF_UP`) or `FIXED_AMOUNT`, capped at `rentalSubtotal`.
- **Remaining due at pickup:** `rentalSubtotal - advanceAmountDue` (never negative, no double-counting).
- **Refundable security deposit:** Tracked separately and never counted as rental income.
- **Total estimated amount:** `rentalSubtotal + additionalChargesTotal + refundableDeposit`.

### 2. Late Return Fee Policy (`LateFeeCalculator`)
- **No arbitrary grace period:** `actualReturnAt <= agreedReturnAt` incurs `0.00`.
- **Ceiling partial overdue period:** Returns strictly after `agreedReturnAt` round overdue seconds UP to the next `HOURLY` (3,600s) or `DAILY` (86,400s) unit.
- Recalculating a settlement replaces auto-generated `LATE_FEE` and `ADDITIONAL_CHARGE` rows atomically so repeated recalculations never create duplicates.

### 3. Final Settlement Accounting (`SettlementCalculator`)
- `totalDeductions = lateFeesTotal + damageDeductionsTotal`
- `totalPayableAmount = originalRentalAmount + additionalChargesTotal + lateFeesTotal + damageDeductionsTotal`
- For rentals that reached handover (`RENTED` / `RETURNED` / `QUALITY_TEST` / `FINAL_SETTLEMENT`):
  - `depositDeductedAmount = min(refundableDeposit, totalDeductions)`
  - `finalRefundableAmount = max(0, refundableDeposit - totalDeductions)`
  - `finalAdditionalAmountDue = max(0, totalDeductions - refundableDeposit)`
- For `CANCELLED` reservations (cancelled before handover under Issue #10 rules): no deposit was held and no late/damage deductions apply (`finalRefundableAmount = 0.00`, `finalAdditionalAmountDue = 0.00`).

---

## REST API Endpoints

### Provider Pricing Rules (`/api/provider/pricing-rules`)

| Method | Path | Access | Description |
|---|---|---|---|
| `POST` | `/api/provider/pricing-rules` | `SHOP_OWNER`, `INDIVIDUAL_LENDER` | Create a pricing rule (`201 Created`) |
| `GET` | `/api/provider/pricing-rules` | `SHOP_OWNER`, `INDIVIDUAL_LENDER`, `ADMIN` | List owned rules (`ADMIN` sees all) |
| `GET` | `/api/provider/pricing-rules/{ruleId}` | Owner or `ADMIN` | Retrieve a pricing rule |
| `PUT` | `/api/provider/pricing-rules/{ruleId}` | Owner only | Update a pricing rule |
| `PATCH` | `/api/provider/pricing-rules/{ruleId}/status` | Owner or `ADMIN` | Activate or deactivate (`{ "active": true/false }`) |

### Reservation Breakdown & Settlement (`/api/reservations/{reservationId}`)

| Method | Path | Access | Description |
|---|---|---|---|
| `GET` | `/api/rental-items/{itemId}/availability` | Public | Includes live backend-calculated `advanceAmountDue`, `remainingPickupAmount`, `additionalChargesTotal`, and late fee policy |
| `GET` | `/api/reservations/{reservationId}/charge-breakdown` | Customer, Provider, or `ADMIN` | Returns immutable reservation charge breakdown snapshot |
| `POST` | `/api/reservations/{reservationId}/settlement/calculate` | Provider or `ADMIN` | Idempotently calculates/recalculates settlement (`{ actualReturnAt?, finalizeSettlement? }`) |
| `POST` | `/api/reservations/{reservationId}/settlement/damage-deductions` | Provider or `ADMIN` | Records a manual provider-reviewed damage deduction (`{ rentalItemId?, inspectionId?, amount, reason }`) and recalculates totals |
| `GET` | `/api/reservations/{reservationId}/settlement` | Customer, Provider, or `ADMIN` | Retrieves full settlement summary and itemized charges/deductions |

### Postman Collection

Import [`docs/postman/Lendivo_Issue_12_Pricing_And_Settlement.postman_collection.json`](postman/Lendivo_Issue_12_Pricing_And_Settlement.postman_collection.json) to test all 14 manual verification scenarios.
