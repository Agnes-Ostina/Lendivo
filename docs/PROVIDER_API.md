# Lendivo – Provider Profiles & Onboarding API

Implemented in modular monolith package `lk.lendivo.provider` and backed by Flyway migration `V2__create_provider_profiles.sql` (`provider_profiles` table).

## Self-Service Provider Endpoints

All endpoints require a valid Bearer JWT and one of the provider roles (`SHOP_OWNER`, `INDIVIDUAL_LENDER`, `RELOCATION_SELLER`). `CUSTOMER` and `ADMIN` accounts receive `403 Forbidden`. Ownership is derived exclusively from `AuthenticatedUserPrincipal`.

- `POST /api/providers/profile` — Create the authenticated user's provider profile (`201 Created`). Rejects duplicate `(user_id, provider_type)` (`409`), role mismatch (`403`), foreign `userId` (`403`), and client-supplied `verificationStatus` (`400`).
- `GET /api/providers/profile[?providerType=...]` — Retrieve the authenticated user's own provider profile (`200 OK`, or `404 PROVIDER_PROFILE_NOT_FOUND` if not yet onboarded).
- `PUT /api/providers/profile[?providerType=...]` — Update permitted mutable fields (`200 OK`). Changing `providerType` or `verificationStatus` is rejected (`400 IMMUTABLE_FIELD_UPDATE`).
- `GET /api/providers/profile/status[?providerType=...]` — Retrieve onboarding completion and verification status (`200 OK`).

## Verification Status & Listing Eligibility Rules

| Provider Type | Initial `verificationStatus` | Admin Review Required | Rental Listing Eligibility (`ProviderEligibilityService`) |
|---|---|---|---|
| `SHOP_OWNER` | `PENDING` | Yes | Eligible only when profile exists and `verificationStatus == APPROVED` |
| `INDIVIDUAL_LENDER` | `PENDING` | Yes (Sri Lankan NIC format validated; manual admin review, **not** government ID verification) | Eligible only when profile exists and `verificationStatus == APPROVED` |
| `RELOCATION_SELLER` | `NOT_REQUIRED` | No | Does not publish rental listings directly; onboarding completes on profile creation |

Future listing and inventory modules should call `ProviderEligibilityService#assertCanPublishListings(userId, providerType)` before allowing listing publication.
