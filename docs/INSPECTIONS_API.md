# Lendivo Pickup & Return Condition Inspections API (Issue #11)

## Overview

The inspection module (`lk.lendivo.inspection`) records separate **Pickup** (`PICKUP`) and **Return** (`RETURN`) condition inspections with private photo evidence stored in PGSTY Silo and independent customer/provider acknowledgements for each reserved item.

> **Scope note:** This module captures, preserves, and displays verifiable handover/return evidence alongside the original catalogue baseline condition. AI damage detection, automated damage classification, and damage-fee calculations/settlements are intentionally excluded from Issue #11.

---

## Database Schema (`V6__create_condition_inspections.sql`)

| Table | Purpose | Key Constraints |
|---|---|---|
| `condition_inspections` | Pickup or return inspection record for a specific reservation item | `UNIQUE (reservation_id, rental_item_id, inspection_type)`, `inspection_type IN ('PICKUP','RETURN')`, `status IN ('NOT_STARTED','IN_PROGRESS','COMPLETED')`, FKs to `reservations`, `reservation_items`, `rental_items`, `users` |
| `inspection_evidence` | Private evidence metadata (binary images stored in Silo, never in PostgreSQL) | `UNIQUE (object_key)`, `content_type IN ('image/jpeg','image/png','image/webp')`, `file_size > 0`, `ON DELETE CASCADE` to `condition_inspections`, tracks `uploaded_by_user_id` & `uploaded_at` |
| `inspection_acknowledgements` | Independent customer & provider acknowledgement records | `UNIQUE (inspection_id, party)`, `party IN ('CUSTOMER','PROVIDER')`, preserves actor, optional note, and timestamp |

Original catalogue condition records (`rental_item_conditions` with `record_type = 'BASELINE'`) and catalogue photos (`rental_item_images`) are never overwritten; they are returned as a read-only `baselineCondition` snapshot for side-by-side comparison.

---

## Lifecycle & Validation Rules

`NOT_STARTED → IN_PROGRESS → COMPLETED`

- **Creation:** Starts as `NOT_STARTED` if created with no condition notes, or `IN_PROGRESS` if notes are provided. Duplicate `PICKUP` or `RETURN` inspections for the same `(reservation_id, rental_item_id, inspection_type)` return `409 DUPLICATE_INSPECTION`.
- **Reservation state guardrails:** Cancelled reservations cannot create inspections (`409 INVALID_INSPECTION_TRANSITION`). `RETURN` inspections require the reservation to have reached at least `RENTED` (`409 INVALID_INSPECTION_TRANSITION`).
- **Updates & Evidence:** Allowed only while `NOT_STARTED` or `IN_PROGRESS` (automatically advancing `NOT_STARTED` → `IN_PROGRESS`). Once `COMPLETED`, notes and evidence are immutable (`409 INVALID_INSPECTION_TRANSITION`).
- **Completion:** Requires `status == IN_PROGRESS`, non-blank `observedCondition` or `conditionNotes`, and **at least 1 uploaded evidence photo** (`400 VALIDATION_ERROR` when evidence is missing).
- **Acknowledgements:** Require `status == COMPLETED` (`409 INVALID_INSPECTION_TRANSITION`). Customer and provider acknowledge independently; duplicate acknowledgement by the same party returns `409 DUPLICATE_ACKNOWLEDGEMENT`.

---

## Silo Object Storage Security

- Reuses `ObjectStorageService` (`S3ObjectStorageService`) and `StorageProperties` configured for PGSTY Silo (`lendivo-uploads` private bucket).
- Validates MIME type (`image/jpeg`, `image/png`, `image/webp`), binary magic bytes, max size (`5 MB` per photo), and max count (`10` photos per inspection).
- Generates unpredictable server-side keys (`inspections/{reservationId}/{inspectionId}/{uuid}.{ext}`); never trusts client filenames/paths or exposes `objectKey` or Silo credentials.
- Performs orphan S3 cleanup if database persistence fails after upload; storage failures return `502 STORAGE_ERROR`.
- Short-lived SigV4 presigned GET URLs are generated only after verifying participant or admin authorization.

---

## Authorization Matrix

| Action | Owning Provider | Owning Customer | Admin | Unrelated User |
|---|:---:|:---:|:---:|:---:|
| List / view inspections & evidence | Yes | Yes | Yes | `403` |
| Create / update / complete inspection | Yes | `403` | Yes | `403` |
| Upload evidence photos (before completion) | Yes | Yes | Yes | `403` |
| Customer acknowledgement | `403` | Yes | `403` | `403` |
| Provider acknowledgement | Yes | `403` | `403` | `403` |

Unauthenticated requests always return `401 Unauthorized`.

---

## REST API Endpoints

Base path: `/api/reservations/{reservationId}/inspections`

| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/` | List all inspections (`PICKUP` and `RETURN`) for a reservation |
| `POST` | `/pickup` | Create a `PICKUP` inspection (`201 Created`) |
| `GET` | `/pickup?rentalItemId=` | Retrieve `PICKUP` inspection(s) |
| `POST` | `/return` | Create a `RETURN` inspection (`201 Created`) |
| `GET` | `/return?rentalItemId=` | Retrieve `RETURN` inspection(s) |
| `GET` | `/{inspectionId}` | Retrieve single inspection with baseline snapshot, evidence, and acknowledgements |
| `PUT` | `/{inspectionId}` | Update condition details while editable |
| `POST` | `/{inspectionId}/evidence` | Upload 1+ photos (`multipart/form-data`, part `files`, optional query param `caption`) |
| `GET` | `/{inspectionId}/evidence` | List evidence metadata with fresh presigned `accessUrl`s |
| `POST` | `/{inspectionId}/complete` | Complete inspection (requires notes + >= 1 photo) |
| `POST` | `/{inspectionId}/acknowledge/customer` | Record customer acknowledgement |
| `POST` | `/{inspectionId}/acknowledge/provider` | Record provider acknowledgement |

### Postman Collection

Import [`docs/postman/Lendivo_Issue_11_Condition_Inspections.postman_collection.json`](postman/Lendivo_Issue_11_Condition_Inspections.postman_collection.json) into Postman and configure collection variables (`baseUrl`, `providerToken`, `customerToken`, `unrelatedToken`, `reservationId`, `rentalItemId`, `pickupInspectionId`, `returnInspectionId`).

---

## Testing

- **Backend:** `.\mvnw.cmd -B clean verify` from `backend/` runs `ConditionInspectionIntegrationTests` (Flyway `V1`–`V6`, lifecycle, missing evidence, duplicates, acknowledgements, RBAC, Silo failure handling).
- **Frontend:** `npm test` from `frontend/` runs `conditionInspections.test.tsx`.
