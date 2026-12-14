# Lendivo Email & In-App Notification API (Issue #16)

## 1. Architecture Overview

The `lk.lendivo.notification` module provides dual-channel notifications across Lendivo's modular monolith:
1. **In-App Notifications (`IN_APP`)** persisted in PostgreSQL (`notifications`) and surfaced across all role dashboards via the header notification bell (`NotificationBell`) and `/notifications` view.
2. **Email Notifications (`EMAIL`)** persisted as outbox records in `notifications` and sent via Spring Mail (`JavaMailSender`) strictly **after** the originating business transaction commits (`@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)`).

### Transaction Safety & Email Failure Isolation
- Business services publish a lightweight `NotificationIntentEvent` through `WorkflowNotificationPublisher` only after domain validation and persistence succeed.
- Persistence and SMTP delivery execute in independent `REQUIRES_NEW` transactions strictly after commit.
- A failed SMTP server or invalid relay never rolls back or corrupts reservations, payments, inspections, settlements, or relocation submissions.
- Failed emails record `delivery_status = 'FAILED'`, increment `attempt_count`, store a sanitized `failure_reason` (credentials redacted), and are retried safely under PostgreSQL row locks (`SELECT ... FOR UPDATE`) up to `NOTIFICATION_MAIL_MAX_RETRIES`.

### Duplicate Prevention (Idempotency)
- Database constraint `uq_notifications_event_recipient_channel UNIQUE (idempotency_key, recipient_user_id, channel)` enforces single delivery per `(event, recipient, channel)`.
- Scheduled reminder runs and retried events never create duplicate in-app rows or duplicate emails.

---

## 2. Integrated Workflow Events & Recipients

| Notification Type | Triggering Module | Recipient(s) | In-App | Email | Related Entity | Idempotency Key Strategy |
|---|---|---|---|---|---|---|
| `ACCOUNT_REGISTERED` | `AuthService.register` | Newly registered user | Yes | Yes | `USER` | `ACCOUNT_REGISTERED:{userId}` |
| `PROVIDER_PROFILE_SUBMITTED` | `ProviderProfileService.createProfile` | Provider user | Yes | Yes | `PROVIDER_PROFILE` | `PROVIDER_SUBMITTED:{profileId}` |
| `PROVIDER_APPROVED` | `AdminPlatformService.approveProvider` | Provider user | Yes | Yes | `PROVIDER_PROFILE` | `PROVIDER_APPROVED:{profileId}:{verifiedAtMs}` |
| `PROVIDER_REJECTED` | `AdminPlatformService.rejectProvider` | Provider user | Yes | Yes | `PROVIDER_PROFILE` | `PROVIDER_REJECTED:{profileId}:{verifiedAtMs}` |
| `RESERVATION_CREATED` | `ReservationService.createReservation` | Customer & Provider | Yes | Yes | `RESERVATION` | `RESERVATION_CREATED:{reservationId}` |
| `RESERVATION_CANCELLED` | `ReservationService.cancelReservation` | Other reservation party (both if Admin cancels) | Yes | Yes | `RESERVATION` | `RESERVATION_CANCELLED:{reservationId}` |
| `PAYMENT_PENDING` | `PaymentWorkflowService.initiatePayment` (Pay-at-Shop) / verified PayHere `status_code=0` | Customer (& Provider for Pay-at-Shop) | Yes | Yes | `PAYMENT_TRANSACTION` | `PAYMENT_PENDING:{transactionId}` |
| `PAYMENT_SUCCEEDED` | `PaymentWorkflowService.processPayHereNotification` (`status_code=2`) | Customer & Provider | Yes | Yes | `PAYMENT_TRANSACTION` | `PAYMENT_SUCCEEDED:{transactionId}` |
| `PAYMENT_FAILED` | `PaymentWorkflowService.processPayHereNotification` (`status_code=-2/-3`) | Customer | Yes | Yes | `PAYMENT_TRANSACTION` | `PAYMENT_FAILED:{transactionId}:{status}` |
| `PAY_AT_SHOP_CONFIRMED` | `PaymentWorkflowService.confirmPhysicalPayment` | Customer | Yes | Yes | `PAYMENT_TRANSACTION` | `PAY_AT_SHOP_CONFIRMED:{transactionId}` |
| `PICKUP_REMINDER` | `ReservationReminderScheduler` (`RESERVED`/`ADVANCE_PAID`) | Customer & Provider | Yes | Yes | `RESERVATION` | `REMINDER:PICKUP:{reservationId}:{startDate}` |
| `RETURN_REMINDER` | `ReservationReminderScheduler` (`RENTED`) | Customer & Provider | Yes | Yes | `RESERVATION` | `REMINDER:RETURN:{reservationId}:{endDate}` |
| `INSPECTION_ACKNOWLEDGED` | `ConditionInspectionService.acknowledge*` | Other party (Provider if Customer acks; Customer if Provider acks) | Yes | Yes | `CONDITION_INSPECTION` | `INSPECTION_ACK:{inspectionId}:{party}` |
| `SETTLEMENT_COMPLETED` | `RentalSettlementService.calculateOrRecalculateSettlement` (`finalizeSettlement=true`) & verified `FINAL_SETTLEMENT` payment | Customer & Provider | Yes | Yes | `RENTAL_SETTLEMENT` | `SETTLEMENT_FINALIZED:{settlementId}` / `SETTLEMENT_PAYMENT_COMPLETED:{txId}` |
| `RELOCATION_INFO_REQUESTED` | `RelocationWorkflowService.requestMoreInformation` | Relocation Seller | Yes | Yes | `RELOCATION_SUBMISSION` | `RELOCATION_INFO_REQ:{subId}:{updatedAtMs}` |
| `RELOCATION_INFO_PROVIDED` | `RelocationWorkflowService.provideMoreInformation` | Assigned Shop Owner | Yes | Yes | `RELOCATION_SUBMISSION` | `RELOCATION_INFO_PROV:{subId}:{updatedAtMs}` |
| `RELOCATION_OFFER_MADE` | `RelocationWorkflowService.createOffer` | Relocation Seller | Yes | Yes | `RELOCATION_SUBMISSION` | `RELOCATION_OFFER_MADE:{offerId}` |
| `RELOCATION_OFFER_ACCEPTED` | `RelocationWorkflowService.acceptOffer` | Assigned Shop Owner | Yes | Yes | `RELOCATION_SUBMISSION` | `RELOCATION_OFFER_ACCEPTED:{offerId}` |
| `RELOCATION_OFFER_DECLINED` | `RelocationWorkflowService.declineOffer` | Assigned Shop Owner | Yes | Yes | `RELOCATION_SUBMISSION` | `RELOCATION_OFFER_DECLINED:{offerId}` |
| `RELOCATION_SHOP_ACCEPTED` | `RelocationWorkflowService.shopAcceptSubmission` | Relocation Seller | Yes | Yes | `RELOCATION_SUBMISSION` | `RELOCATION_SHOP_ACCEPTED:{subId}` |
| `RELOCATION_REJECTED` | `RelocationWorkflowService.rejectSubmission` | Relocation Seller | Yes | Yes | `RELOCATION_SUBMISSION` | `RELOCATION_REJECTED:{subId}` |
| `RELOCATION_COMPLETED` | `RelocationWorkflowService.convertToInventory` | Relocation Seller | Yes | Yes | `RELOCATION_SUBMISSION` | `RELOCATION_COMPLETED:{subId}` |

---

## 3. REST API Endpoints

All endpoints require a valid JWT (`Authorization: Bearer <token>`). The recipient is always derived server-side from `AuthenticatedUserPrincipal`.

### `GET /api/notifications`
Returns paginated `IN_APP` notifications for the authenticated user, sorted newest first.

**Query Parameters:**
| Parameter | Type | Default | Description |
|---|---|---|---|
| `unreadOnly` | boolean | `false` | When `true`, returns only unread notifications |
| `page` | integer | `0` | Zero-based page index (`>= 0`) |
| `size` | integer | `20` | Page size (`1`–`100`) |

**Response (`200 OK`):**
```json
{
  "items": [
    {
      "id": "8f2b7d42-9c83-45ef-9fd0-81c92231c001",
      "notificationType": "RESERVATION_CREATED",
      "title": "Reservation Confirmed (LDV-2026-1001)",
      "message": "Your reservation LDV-2026-1001 with Colombo Pro Shop for 2026-12-20 to 2026-12-22 has been created.",
      "relatedEntityType": "RESERVATION",
      "relatedEntityId": "5a3492f1-23c1-44f2-a812-2b3058f3f991",
      "actionUrl": "/reservations",
      "read": false,
      "readAt": null,
      "createdAt": "2026-12-14T10:00:00Z"
    }
  ],
  "page": 0,
  "size": 20,
  "totalElements": 1,
  "totalPages": 1,
  "hasNext": false,
  "hasPrevious": false,
  "unreadCount": 1
}
```

### `GET /api/notifications/unread-count`
Returns the authenticated user's unread `IN_APP` notification count.

**Response (`200 OK`):**
```json
{
  "unreadCount": 3
}
```

### `PATCH /api/notifications/{notificationId}/read`
Marks a single notification as read. Returns `403 NOTIFICATION_ACCESS_DENIED` if the notification belongs to another user, or `404 NOTIFICATION_NOT_FOUND` if not found.

**Response (`200 OK`):** Returns the updated `NotificationResponse` with `read: true` and `readAt` timestamp.

### `PATCH /api/notifications/read-all`
Marks all unread `IN_APP` notifications for the authenticated user as read.

**Response (`200 OK`):**
```json
{
  "updatedCount": 3,
  "unreadCount": 0
}
```

---

## 4. SMTP & Reminder Configuration

All mail credentials are loaded from environment variables (or the gitignored root `.env`). See `.env.example` for safe placeholders:

| Variable | Default | Description |
|---|---|---|
| `MAIL_ENABLED` | `false` | Master switch for SMTP delivery (`false` marks email outbox rows `SKIPPED`) |
| `MAIL_HOST` | *(empty)* | SMTP server host (e.g. `smtp.gmail.com`, Mailtrap, or local Mailpit `localhost`) |
| `MAIL_PORT` | `587` | SMTP server port |
| `MAIL_USERNAME` | *(empty)* | SMTP account username (never committed) |
| `MAIL_PASSWORD` | *(empty)* | SMTP password / app password (never committed) |
| `MAIL_FROM` | `no-reply@lendivo.local` | Sender address on outgoing Lendivo emails |
| `MAIL_SMTP_AUTH` | `true` | Enable SMTP authentication |
| `MAIL_SMTP_STARTTLS_ENABLE` | `true` | Enable STARTTLS encryption |
| `APP_BASE_URL` | `http://localhost:5173` | Base URL used for navigation links inside notification emails |
| `NOTIFICATION_MAIL_MAX_RETRIES` | `3` | Maximum delivery attempts for failed email outbox rows |
| `NOTIFICATION_PICKUP_REMINDER_DAYS` | `1` | Days ahead of `startDate` to send pickup reminders (`RESERVED`/`ADVANCE_PAID`) |
| `NOTIFICATION_RETURN_REMINDER_DAYS` | `1` | Days ahead of `endDate` to send return reminders (`RENTED`) |
| `NOTIFICATION_SCHEDULER_ENABLED` | `true` | Enables scheduled reminder and email retry jobs (`false` in automated tests) |
| `NOTIFICATION_REMINDER_CRON` | `0 0 8 * * *` | Cron schedule for upcoming pickup/return reminders |
| `NOTIFICATION_EMAIL_RETRY_MS` | `300000` | Fixed delay (ms) between safe retries of failed email outbox records |

### Local Development & Testing
- Keep `MAIL_ENABLED=false` during normal local testing without an SMTP server; in-app notifications still persist and function normally while email outbox records are recorded as `SKIPPED`.
- To test real SMTP email rendering locally without external credentials, run a local SMTP capture tool such as Mailpit (`localhost:1025`), set `MAIL_ENABLED=true`, `MAIL_HOST=localhost`, `MAIL_PORT=1025`, `MAIL_SMTP_AUTH=false`, `MAIL_SMTP_STARTTLS_ENABLE=false` in your local `.env`.
- Automated tests mock `JavaMailSender` and never require live SMTP credentials.
