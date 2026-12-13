# Lendivo Payment Workflow & Transaction API (Issue #13)

## Overview

The Lendivo payment module (`lk.lendivo.payment`) integrates **PayHere Sandbox Checkout** and **Pay-at-Shop (physical counter confirmation)** with the existing Reservation (Issue #10), Condition Inspection (Issue #11), and Pricing & Settlement (Issue #12) workflows.

### Core Financial & Security Principles

- **Backend-authoritative amounts:** Payable amounts are always resolved on the backend from persisted `reservation_charge_breakdowns` and `rental_settlements` records. Frontend input never determines the payable amount; if an optional `expectedAmount` is passed and mismatches, the request is rejected (`400 VALIDATION_ERROR`).
- **Return URL is UX-only:** Returning from PayHere to `/payments/return` or `/payments/cancel` NEVER marks a transaction as paid or advances a reservation. Only a verified server-to-server `POST /api/payments/payhere/notify` callback (or an authorized provider physical confirmation) updates payment and reservation states.
- **No card data stored:** Lendivo never stores PAN/card numbers, CVV, PINs, or card expiry dates.
- **No secret leakage:** `PAYHERE_MERCHANT_SECRET` is loaded strictly from environment configuration on the backend and is never returned in API responses, frontend code, or logs.
- **Decimal-safe accounting:** All monetary columns use PostgreSQL `NUMERIC(12, 2)` and Java `BigDecimal` (`HALF_UP`, scale 2).
- **No fake refunds or escrow:** Refundable deposit balances from Issue #12 are displayed transparently as calculated settlement balances, never misrepresented as completed automated bank refunds or regulated escrow.

---

## Payment Methods & Stages

### Payment Methods (`PaymentMethod`)
1. `PAYHERE_ONLINE` — Online checkout via **PayHere Sandbox** (`https://sandbox.payhere.lk/pay/checkout`).
2. `PAY_AT_SHOP` — Physical counter payment at the provider's shop, available **only** when the provider enables `payAtShopEnabled = true` in their payment settings.

### Payment Stages (`PaymentPurpose`) & Lifecycle Integration
| Stage | Authoritative Source | Required Reservation Status | Transition on Verified Success |
|---|---|---|---|
| `ADVANCE_PAYMENT` | `reservation_charge_breakdowns.advance_amount_due` | `RESERVED` | `RESERVED → ADVANCE_PAID` |
| `REMAINING_PICKUP` | `reservation_charge_breakdowns.remaining_pickup_amount` | `ADVANCE_PAID` (or `RESERVED` if `advance_amount_due == 0`) | `ADVANCE_PAID → RENTED` |
| `ADDITIONAL_CHARGES` | `reservation_charge_breakdowns.additional_charges_total` | Not `CANCELLED` / `FINAL_SETTLEMENT` | Recorded as `SUCCEEDED` (no status jump) |
| `FINAL_SETTLEMENT` | `rental_settlements.final_additional_amount_due` | `RETURNED`, `QUALITY_TEST`, or `FINAL_SETTLEMENT` | `QUALITY_TEST → FINAL_SETTLEMENT` |

### Transaction Statuses (`PaymentStatus`)
- `PENDING` — Initiated; awaiting verified PayHere callback or authorized provider physical confirmation.
- `SUCCEEDED` — Verified by PayHere (`status_code = 2`) or confirmed by owning provider (`PAY_AT_SHOP`).
- `FAILED` — PayHere `status_code = -2`.
- `CANCELLED` — PayHere `status_code = -1` or superseded before completion.
- `CHARGED_BACK` — PayHere `status_code = -3`.

---

## Configuration (PayHere Sandbox Only)

Environment variables (documented in root `.env.example`):

| Variable | Default | Description |
|---|---|---|
| `PAYMENT_DEFAULT_CURRENCY` | `LKR` | Authoritative currency code for all payments |
| `PAYHERE_SANDBOX` | `true` | Must remain `true`; live mode is rejected |
| `PAYHERE_MERCHANT_ID` | *(empty — required for sandbox checkout)* | PayHere Sandbox Merchant ID |
| `PAYHERE_MERCHANT_SECRET` | *(empty — required for sandbox checkout)* | PayHere Sandbox Merchant Secret (for your registered app/domain) |
| `PAYHERE_CHECKOUT_URL` | `https://sandbox.payhere.lk/pay/checkout` | Must point to `sandbox.payhere.lk` |
| `PAYHERE_NOTIFY_URL` | `http://localhost:8080/api/payments/payhere/notify` | Publicly reachable callback URL for PayHere server notifications |
| `PAYHERE_RETURN_URL` | `http://localhost:5173/payments/return` | Browser redirect after checkout approval (UX only) |
| `PAYHERE_CANCEL_URL` | `http://localhost:5173/payments/cancel` | Browser redirect when customer cancels checkout (UX only) |

---

## API Endpoints

### 1. Get Provider Payment Settings
- **Endpoint:** `GET /api/provider/payment-settings`
- **Auth:** `SHOP_OWNER`, `INDIVIDUAL_LENDER`, `ADMIN`
- **Query Params:** `providerProfileId` (optional UUID)
- **Response (`200 OK`):**
```json
{
  "providerProfileId": "9a1c3f10-1111-4b2c-8a9e-000000000001",
  "providerDisplayName": "Colombo Gear Hub",
  "onlinePaymentEnabled": true,
  "payAtShopEnabled": false,
  "updatedAt": "2026-12-13T09:00:00Z"
}
```

### 2. Update Provider Payment Settings
- **Endpoint:** `PUT /api/provider/payment-settings`
- **Auth:** `SHOP_OWNER`, `INDIVIDUAL_LENDER`, `ADMIN` (must own the profile unless `ADMIN`)
- **Request:**
```json
{
  "onlinePaymentEnabled": true,
  "payAtShopEnabled": true
}
```
- **Validation:** At least one of `onlinePaymentEnabled` or `payAtShopEnabled` must be `true` (`400 VALIDATION_ERROR`).

### 3. Initiate Payment (Online PayHere Sandbox or Pay-at-Shop Selection)
- **Endpoint:** `POST /api/payments/initiate`
- **Auth:** `CUSTOMER` (must own the reservation; otherwise `403 PAYMENT_ACCESS_DENIED`)
- **Request (`InitiatePaymentRequest`):**
```json
{
  "reservationId": "3f8b1c40-2222-4a1d-9c3a-000000000002",
  "paymentPurpose": "ADVANCE_PAYMENT",
  "paymentMethod": "PAYHERE_ONLINE",
  "currency": "LKR"
}
```
*(Optional `expectedAmount` may be included for tamper check; if supplied and unequal to the backend authoritative amount, returns `400 VALIDATION_ERROR`.)*
- **Response (`201 Created`):**
  Returns `transaction` (including `internalReference`, `status: "PENDING"`, `attempts`) and `payHereCheckout` (for `PAYHERE_ONLINE` only; `null` for `PAY_AT_SHOP`). `payHereCheckout` contains the signed Checkout form fields (`checkoutUrl`, `merchantId`, `orderId`, `amount`, `currency`, `hash`, customer billing fields) and **never** includes `merchantSecret`.

### 4. PayHere Server-to-Server Notification Callback
- **Endpoint:** `POST /api/payments/payhere/notify`
- **Auth:** Public (`permitAll`), authenticated cryptographically via `merchant_id` + `md5sig`.
- **Content-Type:** `application/x-www-form-urlencoded`
- **Parameters:** `merchant_id`, `order_id`, `payment_id`, `payhere_amount`, `payhere_currency`, `status_code`, `md5sig`, `status_message` (optional).
- **Signature Verification (Official PayHere Specification):**
  - Checkout `hash`: `UPPER(MD5(merchant_id + order_id + format(amount, "0.00") + currency + UPPER(MD5(merchant_secret))))`
  - Callback `md5sig`: `UPPER(MD5(merchant_id + order_id + payhere_amount + payhere_currency + status_code + UPPER(MD5(merchant_secret))))`
  - Verified with constant-time comparison (`MessageDigest.isEqual`).
- **Idempotency & Concurrency Guarantees:**
  - Acquires PostgreSQL row locks (`SELECT ... FOR UPDATE`) in deterministic global order (`Reservation → PaymentTransaction`).
  - Partial unique index `uq_payment_tx_succeeded_per_stage` prevents two `SUCCEEDED` transactions for the same `(reservation_id, payment_purpose)`.
  - Duplicate `status_code = 2` callbacks return `200 OK` with `processingStatus: "DUPLICATE_IGNORED"` and do NOT create duplicate reservation status transitions.
  - Late failed/cancelled/pending callbacks after a verified `SUCCEEDED` transaction return `200 OK` with `processingStatus: "IGNORED_ALREADY_SUCCEEDED"` and NEVER overwrite `SUCCEEDED`.
  - Every callback (including rejected invalid-signature / merchant / amount / currency / unknown-order attempts) is durably persisted to `payment_gateway_callbacks` in an independent audit transaction (`REQUIRES_NEW`).

### 5. Confirm Physical Payment (Pay-at-Shop)
- **Endpoint:** `POST /api/payments/pay-at-shop/confirm`
- **Auth:** Owning `SHOP_OWNER` / `INDIVIDUAL_LENDER` or `ADMIN`. Customers cannot confirm their own payments (`403`).
- **Request (`ConfirmPhysicalPaymentRequest`):**
```json
{
  "transactionId": "7c2e9d10-3333-4f8b-a111-000000000003",
  "confirmedAmount": 1800.00,
  "currency": "LKR",
  "receiptReference": "RCP-2026-001",
  "notes": "Received cash at Colombo counter"
}
```
- **Validation:** `confirmedAmount` must exactly match the transaction's authoritative amount (partial physical payments are rejected with `400 VALIDATION_ERROR`). Duplicate confirmations are rejected with `409 PAYMENT_CONFLICT`.

### 6. Retrieve Reservation Payment Summary
- **Endpoint:** `GET /api/reservations/{reservationId}/payments`
- **Auth:** Owning `CUSTOMER`, owning provider, or `ADMIN`.
- **Response (`200 OK`):** Returns allowed methods (`onlinePaymentEnabled`, `payAtShopEnabled`), authoritative stage totals and paid flags, Issue #12 settlement figures, `totalVerifiedPaid`, and ordered `transactions`.

### 7. Retrieve Payment Transaction Detail
- **Endpoint:** `GET /api/payments/{paymentId}`
- **Auth:** Owning `CUSTOMER`, owning provider, or `ADMIN`.
- **Response (`200 OK`):** Full transaction including `attempts`, `physicalConfirmation`, and safe `callbacks` audit records.

### 8. Customer & Provider Payment History
- `GET /api/payments/customer/history` (`CUSTOMER`)
- `GET /api/payments/provider/history?status=PENDING&paymentMethod=PAY_AT_SHOP` (`SHOP_OWNER`, `INDIVIDUAL_LENDER`, `ADMIN`)

---

## Error Responses

All error responses use Lendivo's standard `ApiErrorResponse` structure:
- `400 VALIDATION_ERROR` — Disabled payment method, invalid currency, manipulated `expectedAmount`, partial physical amount, or disabling all payment methods.
- `400 INVALID_MERCHANT_ID` / `INVALID_CALLBACK_SIGNATURE` / `CALLBACK_AMOUNT_MISMATCH` / `CALLBACK_CURRENCY_MISMATCH` / `INVALID_CALLBACK_PAYLOAD` — Rejected PayHere callbacks.
- `403 PAYMENT_ACCESS_DENIED` — Customer accessing another customer's reservation/payment, customer trying to confirm pay-at-shop, or provider acting on another provider's reservation.
- `404 PAYMENT_NOT_FOUND` / `RESERVATION_NOT_FOUND` / `UNKNOWN_PAYMENT_REFERENCE`.
- `409 PAYMENT_CONFLICT` — Stage already paid, reservation cancelled or in invalid status, duplicate physical confirmation.
- `503 PAYMENT_GATEWAY_NOT_CONFIGURED` — PayHere Sandbox credentials missing or non-sandbox configuration detected.

---

## Manual PayHere Sandbox Testing Procedure

> **Note:** Automated tests verify all signature calculations, callback states, tamper rejections, idempotency, concurrency, and pay-at-shop flows locally without requiring live PayHere network connectivity. To execute an end-to-end live **PayHere Sandbox** test manually, follow these steps:

1. **Create / configure a PayHere Sandbox account:**
   - Sign in at https://sandbox.payhere.lk/ and note your **Sandbox Merchant ID**.
   - Under *Integrations → Domains & Credentials*, register your callback domain (or tunnel domain) and generate a **Sandbox Merchant Secret**.
2. **Expose local backend callback URL (`notify_url`):**
   - PayHere's sandbox servers cannot POST callbacks directly to `http://localhost:8080`.
   - Start an approved development tunnel pointing to port `8080` (for example `ngrok http 8080` or Cloudflare Tunnel `cloudflared tunnel --url http://localhost:8080`), then copy the HTTPS public URL:
     `PAYHERE_NOTIFY_URL=https://<your-tunnel-host>/api/payments/payhere/notify`
3. **Update local root `.env` (never commit `.env`):**
   - Set `PAYHERE_SANDBOX=true`, `PAYHERE_MERCHANT_ID=<sandbox-id>`, `PAYHERE_MERCHANT_SECRET=<sandbox-secret>`, `PAYHERE_NOTIFY_URL=https://<your-tunnel-host>/api/payments/payhere/notify`.
4. **Start PostgreSQL, backend, and frontend:**
   - Ensure Docker PostgreSQL (`5433`) and Silo (`9000`) are running, start Spring Boot (`.\mvnw.cmd spring-boot:run`), and start Vite (`npm run dev`).
5. **Test online sandbox payment:**
   - Sign in as a Customer, open a `RESERVED` reservation → **Payments**, select **Advance Payment** + **PayHere Sandbox (Online)**, click **Initiate PayHere Sandbox checkout**, and submit **Continue to PayHere Sandbox**.
   - Complete payment on PayHere Sandbox using PayHere's official sandbox test cards (`status_code = 2` for success, decline test card for `status_code = -2`, or cancel on checkout for `-1`).
   - After redirect to `/payments/return`, verify the UI does NOT fake success; sign back in and click **Refresh payment status** to verify `SUCCEEDED` and reservation transition `RESERVED → ADVANCE_PAID`.
6. **Test invalid signature & duplicate callback protection:**
   - Use Postman (`Lendivo_Issue_13_Payment_Workflow.postman_collection.json`) to POST a tampered `md5sig` (`400 INVALID_CALLBACK_SIGNATURE`), then replay a verified `status_code = 2` callback (`200 DUPLICATE_IGNORED`) and confirm reservation status history has no duplicate transition.
7. **Test Pay-at-Shop independently (no tunnel required):**
   - Sign in as Shop Owner → **Payments** → enable **Pay at Shop** → save.
   - Sign in as Customer → reservation **Payments** → select **Pay at Shop** → observe `Pending Verification`.
   - Sign in as Shop Owner → confirm exact amount with receipt reference → verify `SUCCEEDED`, actor/timestamp audit record, and reservation status advancement.
