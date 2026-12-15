# Lendivo

A multi-vendor rental, resale, and relocation marketplace with an integrated shop management platform.

## Implemented Phase 2 Functionality

- **Identity & Role-Based Security (Issues #2, #4, #5):** Stateless JWT (`HS256`) authentication, BCrypt password hashing, in-memory frontend access tokens, protected routes, and 5 roles (`CUSTOMER`, `SHOP_OWNER`, `INDIVIDUAL_LENDER`, `RELOCATION_SELLER`, `ADMIN`).
- **Provider Profiles & Onboarding (Issue #6):** Role-scoped provider profiles with admin verification workflow (`PENDING` / `APPROVED` / `REJECTED`) for `SHOP_OWNER` & `INDIVIDUAL_LENDER` and `NOT_REQUIRED` completion for `RELOCATION_SELLER`.
- **Rental Shop Management & Locations (Issue #7):** Multi-branch shop management with operating hours validation, paired GPS coordinates, primary branch enforcement, and soft deactivation.
- **Rental Item Catalogue & Inventory (Issue #8):** Exclusive shop/individual-lender ownership, baseline condition tracking, draft/publish/unpublish lifecycle, and private image storage via PGSTY Silo S3-compatible object storage with magic-byte validation and short-lived SigV4 presigned URLs.
- **Marketplace Discovery & Provider Comparison (Issue #9):** Unified public search, category/provider/location/price filtering, sorting, pagination, and side-by-side comparison across shops and individual lenders.
- **Date-Based Availability & Reservations (Issue #10):** Pessimistic row-locked (`SELECT ... FOR UPDATE`) single-provider reservation booking preventing overlapping double-bookings, status transition history, and cancellation inventory release.
- **Pickup & Return Condition Inspections (Issue #11):** Separate pickup and return inspections, timestamped private photo evidence, baseline condition reference, and independent customer/provider acknowledgements.
- **Provider Pricing Rules & Rental Settlement (Issue #12):** Immutable reservation charge breakdown snapshots, configurable advance/deposit/late-fee/additional charges, provider-reviewed damage deductions, and final settlement deposit refund/balance calculation.
- **Payment Workflow & Transaction Records (Issue #13):** Backend-authoritative **PayHere Sandbox** checkout with cryptographic `md5sig` server callback verification & idempotency plus **Pay-at-Shop** physical confirmation.
- **Relocation Sell-to-Shop Workflow (Issue #14):** Household item submissions, photo uploads, shop review & info requests, structured offers, seller accept/decline, explicit shop acquisition acceptance, and authorized conversion into `DRAFT` shop catalogue inventory.
- **Admin Dashboard & Platform Management (Issue #15):** Strict `ADMIN`-only operational dashboard, user enable/disable preserving historical records, provider verification approve/reject, listing moderation (`DEACTIVATED` -> `UNPUBLISHED`), read-only reservation/payment oversight, and immutable `admin_audit_logs`.
- **Email & In-App Notifications (Issue #16):** Dual-channel in-app notifications (`/api/notifications/**`, header `NotificationBell`, `/notifications`) and `AFTER_COMMIT` failure-isolated SMTP email outbox with idempotency, retries, and configurable pickup/return reminders.

## Technology Stack

- **Frontend:** React 19 + TypeScript + Vite 6 + Vitest + React Testing Library + ESLint 9
- **Backend:** Java 21 + Spring Boot 3.4.2 + Spring Security + Spring Data JPA + Spring Mail + Maven Wrapper (`3.9.11`)
- **Database:** PostgreSQL 17 + Flyway (`V1`–`V12`, Hibernate `ddl-auto: validate`)
- **Object Storage:** PGSTY Silo (MinIO/S3-compatible private bucket `lendivo-uploads`)
- **Payments (Sandbox):** PayHere Sandbox (`sandbox.payhere.lk`) + Pay-at-Shop
- **Infrastructure & CI:** Docker Compose + GitHub Actions (`.github/workflows/ci.yml`)

## Architecture Overview

Lendivo follows a **modular monolith** architecture under `backend/src/main/java/lk/lendivo/`:
`identity`, `provider`, `shop`, `catalogue`, `marketplace`, `reservation`, `inspection`, `pricing`, `payment`, `relocation`, `admin`, `notification`, `storage`, and `common`.

```text
lendivo/
├── frontend/       React + TypeScript + Vite SPA & Vitest suite
├── backend/        Spring Boot modular monolith REST API & JUnit/MockMvc suites
├── infrastructure/ Docker Compose (PostgreSQL 17 + PGSTY Silo)
├── docs/           API specs, Phase 2 Testing & Security Report, Postman collections
└── .github/        GitHub Actions CI workflow & templates
```

## Prerequisites

- Node.js 22 LTS & npm
- Java 21 (JDK 21)
- Docker Desktop with Docker Compose
- Maven is not required: use `backend/mvnw` (macOS/Linux) or `backend/mvnw.cmd` (Windows).

## Local Setup & Running

### 1. Environment Configuration

Copy `.env.example` to `.env` in the repository root and set required secret values (`POSTGRES_PASSWORD`, `DB_PASSWORD`, `MINIO_ROOT_PASSWORD`, `JWT_SECRET` ≥ 32 UTF-8 bytes; optional `PAYHERE_*` sandbox credentials and `MAIL_*` SMTP credentials). `.env` is gitignored — **never commit real credentials**.

```powershell
Copy-Item .env.example .env
```

> If a local PostgreSQL already listens on `5432`, set `POSTGRES_PORT=5433` and `DB_URL=jdbc:postgresql://localhost:5433/lendivo` in `.env`.

### 2. Start Infrastructure (PostgreSQL 17 & PGSTY Silo)

Run from the repository root (published strictly on `127.0.0.1`):

```powershell
docker compose --env-file .env -f infrastructure/docker-compose.yml up -d
```

- PostgreSQL: `127.0.0.1:${POSTGRES_PORT}` (database `lendivo`)
- Silo S3 API: `http://127.0.0.1:9000` (private bucket `lendivo-uploads`)
- Silo Console: `http://127.0.0.1:9001`

### 3. Start Backend

```powershell
cd backend
.\mvnw.cmd spring-boot:run
```

Backend health check: `http://localhost:8080/api/health`

### 4. Start Frontend

```powershell
cd frontend
npm ci
npm run dev
```

Frontend URL: `http://localhost:5173`

> **Frontend session security note:** Access tokens are stored strictly in memory (never in `localStorage` or `sessionStorage`). Refreshing the browser clears the in-memory session and requires signing in again.

## Testing Commands

### Backend (requires PostgreSQL container running)

```powershell
cd backend
.\mvnw.cmd -B clean verify
```

### Frontend

```powershell
cd frontend
npm run lint
npm test
npm run build
```

## Documentation & Postman Collections

- **Phase 2 Verification Report:** `docs/PHASE_2_TESTING_AND_SECURITY_REPORT.md`
- **API Specifications:** `docs/PROVIDER_API.md`, `docs/SHOP_API.md`, `docs/CATALOGUE_API.md`, `docs/MARKETPLACE_API.md`, `docs/RESERVATIONS_API.md`, `docs/INSPECTIONS_API.md`, `docs/PRICING_AND_SETTLEMENT_API.md`, `docs/PAYMENT_API.md`, `docs/RELOCATION_API.md`, `docs/ADMIN_API.md`, `docs/NOTIFICATION_API.md`
- **Consolidated Phase 2 Postman Collection:** `docs/postman/Lendivo_Phase_2_Integration_Testing.postman_collection.json` (plus module collections under `docs/postman/`)

## Known Limitations

- **PayHere Sandbox live callback testing:** Requires valid Sandbox Merchant credentials and a publicly reachable HTTPS tunnel (`PAYHERE_NOTIFY_URL`) because PayHere servers cannot reach `localhost:8080`. Automated tests verify signature/idempotency/concurrency against controlled callback requests.
- **SMTP email delivery:** Disabled by default (`MAIL_ENABLED=false`) for local development; automated tests verify composition, delivery, failure isolation, credential redaction, and safe retries via mocked `JavaMailSender`. Configure a local SMTP capture server (e.g., Mailpit) or real SMTP relay in `.env` for live inbox testing.
- **No automated bank refunds / escrow:** Deposit refund figures are calculated settlement balances rather than live bank disbursements.
- **NIC verification:** Individual lender NIC format is validated client/server-side and reviewed manually by an Admin; no external government ID API is integrated.
- **Browser refresh session reset:** In-memory JWT storage intentionally requires signing in again after a full page reload (no refresh token endpoint).
