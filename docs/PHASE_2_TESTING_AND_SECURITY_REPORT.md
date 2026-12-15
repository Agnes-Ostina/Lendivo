# Lendivo — Phase 2 Testing, Integration & Security Report (Issue #17)

**Date:** 2026-12-15  
**Branch:** `feature/issue-17-e2e-security-integration` (targeting `dev`)  
**Database Verified Against:** Local Docker PostgreSQL 17.12 (`lendivo-postgres` on `127.0.0.1:5433`, database `lendivo`; isolated disposable PostgreSQL schemas used for clean and upgrade Flyway verification — existing development schema untouched)  
**Object Storage Verified Against:** Local Docker PGSTY Silo (`lendivo-minio` on `127.0.0.1:9000`, private bucket `lendivo-uploads`) + mocked `ObjectStorageService` in unit/integration tests

---

## 1. Scope of Verification & Phase 2 Implementation Audit

| Module (Issue) | Implementation | Existing Tests | Coverage Added in Issue #17 | Defects / Fixes | Status |
|---|---|---|---|---|---|
| **Identity & Auth (#2, #4, #5)** | `lk.lendivo.identity`, `AuthProvider`, `ProtectedRoute`, `LoginPage`, `RegisterPage` | `AuthIntegrationTests`, `JwtServiceAndPropertiesTests`, `authForms.test.tsx`, `routingAndAuth.test.tsx` | Tampered JWT, disabled-user blocking, 401/403 cross-module checks | None | **PASS** |
| **Provider Profiles & Onboarding (#6)** | `lk.lendivo.provider`, `ProviderOnboardingPage`, `ProviderProfilePage` | `ProviderProfileIntegrationTests`, `providerOnboarding.test.tsx` | E2E onboarding/approval/rejection in `Phase2EndToEndJourneysIntegrationTests` | Fixed async flake in `providerOnboarding.test.tsx` (`findByLabelText`) | **PASS** |
| **Rental Shops & Locations (#7)** | `lk.lendivo.shop`, `ShopManagementPage` | `ShopManagementIntegrationTests`, `OperatingHoursValidatorTests`, `shopManagement.test.tsx` | Cross-provider shop/location IDOR checks, E2E shop setup | None | **PASS** |
| **Rental Catalogue & Inventory (#8)** | `lk.lendivo.catalogue`, `lk.lendivo.storage`, `InventoryManagementPage` | `RentalItemCatalogueIntegrationTests`, `inventoryManagement.test.tsx` | Magic-byte spoofing, empty/invalid MIME, unauthorized upload, admin `DEACTIVATED` publish block | Updated `docs/CATALOGUE_API.md` for `DEACTIVATED` | **PASS** |
| **Marketplace Discovery (#9)** | `lk.lendivo.marketplace`, `MarketplacePage`, `MarketplaceItemDetailPage` | `MarketplaceDiscoveryIntegrationTests`, `marketplaceDiscovery.test.tsx` | E2E search/filter/detail visibility for published vs draft/deactivated listings | Hardened `buildShortConditionLabel` null safety in `marketplace.ts`; updated `docs/MARKETPLACE_API.md` | **PASS** |
| **Availability & Reservations (#10)** | `lk.lendivo.reservation`, `CustomerReservationsPage`, `ProviderReservationsPage` | `RentalReservationIntegrationTests`, `reservations.test.tsx` | 2-customer single-unit concurrency test + non-overlapping booking + cross-customer IDOR | None | **PASS** |
| **Condition Inspections (#11)** | `lk.lendivo.inspection`, `ReservationInspectionsPage` | `ConditionInspectionIntegrationTests`, `conditionInspections.test.tsx` | E2E pickup + return inspections, private evidence `401`/`403`/`200` access control | None | **PASS** |
| **Pricing & Settlement (#12)** | `lk.lendivo.pricing`, `ProviderPricingRulesPage`, `ReservationSettlementPage` | `PricingAndSettlementIntegrationTests`, `LateFeeCalculatorTests`, `RentalPricingCalculatorTests`, `SettlementCalculatorTests`, `pricingAndSettlement.test.tsx` | E2E advance + damage deduction + final refund verification | None | **PASS** |
| **Payment Workflow (#13)** | `lk.lendivo.payment`, `ReservationPaymentsPage`, `ProviderPaymentsPage`, `PaymentReturnPage` | `PaymentWorkflowIntegrationTests`, `PayHereGatewayServiceTests`, `paymentWorkflow.test.tsx` | 3-way concurrent PayHere callback idempotency + late callback after `SUCCEEDED` + invalid sig + unknown ref + cross-user payment IDOR | None | **PASS** |
| **Relocation Sell-to-Shop (#14)** | `lk.lendivo.relocation`, `RelocationSellerPage`, `ShopRelocationReviewPage` | `RelocationWorkflowIntegrationTests`, `RelocationStateMachineTests`, `relocationWorkflow.test.tsx` | E2E seller -> shop review -> info -> offer -> accept -> explicit `SHOP_ACCEPTED` -> `DRAFT` inventory conversion (never auto-published) + IDOR | None | **PASS** |
| **Admin Dashboard (#15)** | `lk.lendivo.admin`, `AdminPortalPage` | `AdminPlatformIntegrationTests`, `adminDashboard.test.tsx` | E2E admin moderation, account disable preserving history, audit log verification, 4-role non-admin `403` | None | **PASS** |
| **Email & In-App Notifications (#16)** | `lk.lendivo.notification`, `NotificationBell`, `NotificationsPage` | `NotificationWorkflowIntegrationTests`, `notifications.test.tsx` | E2E notification verification across all journeys + cross-user notification IDOR + UI bell flow | None | **PASS** |
| **CI & Build Pipeline** | `.github/workflows/ci.yml`, `frontend/vite.config.ts` | Backend `clean verify`, Frontend `lint` & `build` | Added `npm test` to Frontend CI job; set `testTimeout: 15000` in `vite.config.ts` | Fixed missing Vitest execution in CI and 5s parallel timeout flake | **PASS** |

---

## 2. Backend Test Results — **PASS**

Command executed:
```powershell
cd backend
.\mvnw.cmd -B clean verify
```
- **Total Tests Executed:** **91** (`Failures: 0`, `Errors: 0`, `Skipped: 0`)
- **Build Artifact:** `backend/target/lendivo-api-0.1.0-SNAPSHOT.jar` built and repackaged (`BUILD SUCCESS`).
- **New Backend Test Files Added in Issue #17:**
  1. `backend/src/test/java/lk/lendivo/integration/DatabaseMigrationUpgradeIntegrationTests.java` (2 tests)
  2. `backend/src/test/java/lk/lendivo/integration/Phase2EndToEndJourneysIntegrationTests.java` (4 tests covering Workflows A, B, C, D, E)
  3. `backend/src/test/java/lk/lendivo/integration/Phase2SecurityAndConcurrencyIntegrationTests.java` (4 tests)

---

## 3. Frontend Test, Lint & Build Results — **PASS**

Commands executed:
```powershell
cd frontend
npm run lint
npm test
npm run build
```
- **ESLint (`npm run lint`):** **PASS** (0 errors, 0 warnings).
- **Vitest (`npm test`):** **PASS** — **14 test files passed (14/14), 49 tests passed (49/49)**.
- **Production Build (`tsc -b && vite build`):** **PASS**.
- **New Frontend Test File Added in Issue #17:**
  - `frontend/src/__tests__/phase2IntegrationFlows.test.tsx` (4 tests covering unauthenticated redirects across all protected Phase 2 routes, role-boundary 403 handling without logout, full Customer Marketplace → Detail → Availability → Reservation → Notifications flow, and 401 session expiration redirect).

---

## 4. End-to-End Workflow Verification — **PASS**

| Journey | Verification Method | Status |
|---|---|---|
| **Workflow A — Customer Rental Journey** | `Phase2EndToEndJourneysIntegrationTests#workflowAAndB_...` + `phase2IntegrationFlows.test.tsx` | **PASS** |
| **Workflow B — Shop Owner Journey** | `Phase2EndToEndJourneysIntegrationTests#workflowAAndB_...` | **PASS** |
| **Workflow C — Individual Lender Journey** | `Phase2EndToEndJourneysIntegrationTests#workflowC_...` | **PASS** |
| **Workflow D — Relocation Seller & Shop Journey** | `Phase2EndToEndJourneysIntegrationTests#workflowD_...` | **PASS** |
| **Workflow E — Admin Journey** | `Phase2EndToEndJourneysIntegrationTests#workflowE_...` | **PASS** |

---

## 5. Reservation Concurrency Results — **PASS**

- Verified in `Phase2SecurityAndConcurrencyIntegrationTests#twoCustomersConcurrentSingleUnitBookingPreventsDoubleBookingAndAllowsNonOverlappingDates` (plus existing `RentalReservationIntegrationTests`).
- Two independent customers concurrently attempted to reserve the same single-unit (`totalQuantity = 1`) rental item for identical overlapping dates using `CountDownLatch` + `ExecutorService`.
- PostgreSQL row-level locking (`SELECT ... FOR UPDATE`) ensured **strictly 1 succeeded (`201 Created`) and 1 failed (`409 Conflict` / `INSUFFICIENT_AVAILABILITY`)** with zero double-booking.
- A subsequent reservation for a non-overlapping date range on the same single-unit item succeeded (`201 Created`).

---

## 6. Payment Callback Idempotency Results — **PASS**

- Verified in `Phase2SecurityAndConcurrencyIntegrationTests#payHereCallbackIdempotencyConcurrencyAndInvalidInputsPreventDuplicateTransactions` (plus `PaymentWorkflowIntegrationTests`).
- **Invalid `md5sig`:** Rejected (`400 Bad Request`); transaction remained `PENDING`.
- **Unknown `order_id`:** Rejected (`404 Not Found`).
- **3 Concurrent Identical Verified `status_code=2` Callbacks:** Exactly 1 returned `PROCESSED` and 2 returned `DUPLICATE_IGNORED`; a single `SUCCEEDED` financial transaction persisted.
- **Late Failure Callback (`status_code=-2`) After `SUCCEEDED`:** Returned `IGNORED_ALREADY_SUCCEEDED` without altering the verified `SUCCEEDED` transaction.

---

## 7. Database Migration & Upgrade Verification — **PASS**

- **Clean Migration (`V1` → `V12`):** Executed in `DatabaseMigrationUpgradeIntegrationTests#cleanDatabaseMigrationV1ToV12CreatesAllTablesConstraintsAndSeedData` on a disposable PostgreSQL schema (`p2_clean_*`). All 12 migrations applied cleanly, validated with Flyway, verified all 32 tables, 5 seeded roles, and 8+ seeded categories, then dropped the disposable schema.
- **Staged Upgrade Migration (`V1`–`V5` → `V6`–`V12`):** Executed in `DatabaseMigrationUpgradeIntegrationTests#stagedUpgradeMigrationFromV5ToV12PreservesExistingUsersShopsItemsAndReservations` on a disposable PostgreSQL schema (`p2_upgrade_*`). Seeded users, provider profile, shop, rental item, and reservation rows under `V5`, upgraded cleanly through `V6`–`V12`, verified all pre-existing rows and foreign keys remained intact, and inserted post-upgrade notification rows referencing upgraded users.
- **Existing Dev Database Safety:** The local `public` schema in `lendivo-postgres` was never dropped, reset, or truncated (`V1`–`V12` all recorded `success = t`; Hibernate `ddl-auto: validate` passing).

---

## 8. Authorization, Ownership (IDOR) & Security Verification — **PASS**

- **Authentication:** Unauthenticated requests and malformed/tampered JWTs return `401 Unauthorized`; disabled user accounts are immediately rejected with `401` on login and `/api/auth/me`.
- **Role-Based Authorization:** Verified across all 5 roles (`CUSTOMER`, `SHOP_OWNER`, `INDIVIDUAL_LENDER`, `RELOCATION_SELLER`, `ADMIN`); all non-admin roles receive `403 Forbidden` on `/api/admin/**`.
- **Cross-User IDOR Checks:** Verified `403 Forbidden` for cross-user read and write attempts on reservations, cancellations, payment details/summaries/initiations, charge breakdowns, inspection evidence, shops, catalogue items, relocation submissions, and notifications.
- **General Checks:** Bean validation + service-level checks enforced across DTOs; JPA/parameterized queries prevent SQL injection; CORS restricted to `CORS_ALLOWED_ORIGINS`; generic `INTERNAL_ERROR` responses prevent stack-trace leakage; `admin_audit_logs` records all sensitive admin actions.

---

## 9. Image Storage & Access Control Results — **PASS**

- **Upload Validation (Automated):** Disallowed MIME types (`text/plain`), spoofed `image/png` with non-PNG magic bytes, empty files, and unauthorized customer upload attempts were rejected (`400` / `403`).
- **Private Inspection Evidence (Automated):** Unauthenticated access (`401`) and unrelated customer access (`403`) rejected; authorized participants receive short-lived SigV4 presigned URLs.
- **Live PGSTY Silo Check (`127.0.0.1:9000`):** Verified `lendivo-minio` container healthy and anonymous HTTP GET to `http://127.0.0.1:9000/lendivo-uploads` returned **HTTP `403`**, confirming the bucket is strictly private.

---

## 10. Secret Scanning & Infrastructure Checks — **PASS (Static Scan) / NOT TESTED (Gitleaks CLI)**

- **Gitleaks CLI:** **NOT TESTED** — `gitleaks` is not installed in the local Windows environment.
- **Static Pattern Scan (`git ls-files`):** **PASS** — Scanned all **487** Git-tracked files for AWS keys, private keys, GitHub tokens, and populated `.env` password/secret assignments. Confirmed zero `.env` files are tracked (only `.env.example` and `frontend/.env.example`), and the single pattern hit (`docs/PAYMENT_API.md:174`) is the literal documentation placeholder `<sandbox-secret>`.
- **Docker Compose & PostgreSQL Health:** **PASS** — `docker compose --env-file .env -f infrastructure/docker-compose.yml config --quiet` exited `0`; `pg_isready` confirmed `lendivo-postgres` accepting connections.

---

## 11. Defects Discovered & Fixes Implemented

| Severity | Defect Discovered | Fix Implemented | Regression Coverage |
|---|---|---|---|
| **Medium** | `.github/workflows/ci.yml` Frontend CI ran `npm run lint` and `npm run build` but did **not** execute `npm test` (Vitest). | Added `Run frontend tests` (`npm test`) step to `.github/workflows/ci.yml`. | Executed `npm test` locally (14/14 files, 49/49 tests). |
| **Medium** | `buildShortConditionLabel` in `frontend/src/types/marketplace.ts` threw `TypeError` if `condition` was null/undefined. | Added null-safe guard `if (!condition || !condition.hasConditionNotes)`. | Covered in `phase2IntegrationFlows.test.tsx`. |
| **Medium** | `frontend/src/__tests__/providerOnboarding.test.tsx:145` had an async race condition (`getByLabelText` before async onboarding check finished) and `inventoryManagement.test.tsx` occasionally exceeded Vitest's default `5000ms` timeout under 14-file parallel runs. | Switched line 145 to `await screen.findByLabelText(...)` and set `testTimeout: 15000` in `frontend/vite.config.ts`. | Verified full 14-file Vitest run passes cleanly (49/49). |
| **Low** | `README.md` still described Lendivo as a Phase 1 scaffold; `docs/CATALOGUE_API.md` and `docs/MARKETPLACE_API.md` omitted `DEACTIVATED` admin moderation status. | Updated `README.md`, `docs/CATALOGUE_API.md`, and `docs/MARKETPLACE_API.md`. | Manual documentation review against codebase. |

---

## 12. Environment-Dependent Checks, Known Limitations & Recommended Next Steps

| Check | Status | Notes |
|---|---|---|
| Live PayHere Sandbox external callback over HTTPS tunnel | **NOT TESTED** | Requires live PayHere Sandbox Merchant credentials and a public HTTPS tunnel (`PAYHERE_NOTIFY_URL`). All cryptographic signature, amount/currency, and concurrent idempotency logic verified via controlled integration tests. |
| Live external SMTP inbox delivery | **NOT TESTED** | Automated tests verified composition, sending, SMTP failure isolation, credential redaction, and safe retry using mocked `JavaMailSender`. Configure local Mailpit or SMTP relay with `MAIL_ENABLED=true` for manual inbox verification. |
| Live authenticated Silo binary upload round-trip | **NOT TESTED** | Live Silo health and private bucket (`403` anonymous) verified; upload/delete/presigned flows verified via mocked `ObjectStorageService` in automated tests. |
| Gitleaks secret scanner CLI | **NOT TESTED** | Not installed locally; mitigated with repository-wide static secret regex scan across all 487 tracked files. |

### Recommended Next Steps (Outside Issue #17 Scope)
1. Configure a GitHub Actions secret-scanning workflow (e.g., Gitleaks Action) on PRs to `dev` and `main`.
2. Add code-splitting (`React.lazy` / Vite `manualChunks`) in a future performance issue to reduce the main frontend bundle below Vite's 500 kB chunk warning.
3. Run a manual smoke pass with a live Mailpit SMTP instance and a PayHere Sandbox HTTPS tunnel prior to final academic demonstration.
