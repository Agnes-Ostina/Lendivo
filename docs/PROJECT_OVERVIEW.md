# Lendivo – Project Overview

## User roles
1. Customer
2. Shop Owner
3. Individual Lender
4. Relocation Seller
5. Administrator

## Core workflows
- Multi-vendor item discovery and date-wise availability.
- Rental reservation and advance payment (PayHere Sandbox).
- Provider-managed inventory, pricing, deposits and booking operations.
- Pickup/return condition evidence and acknowledgement.
- Relocation seller submits belongings; shops make offers; accepted items can enter shop rental inventory.
- Admin manages platform users, shop approvals, lender review and disputes.

## Important scope boundaries
- Individual lender onboarding uses NIC format validation and manual admin review; it is not government identity verification.
- Escrow is simulated using payment/settlement states and an auditable ledger; it is not a real escrow service.
- Buy Now/resale is a lower-priority scope item according to the proposal.
- Delivery, insurance, rent-to-own and real escrow are future possibilities, not initial implementation commitments.

## Development principle
Build vertical slices: implement a user workflow across React, Spring Boot, PostgreSQL and tests before moving to the next workflow.
