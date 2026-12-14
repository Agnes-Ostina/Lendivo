package lk.lendivo.notification.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import lk.lendivo.identity.domain.RoleCode;
import lk.lendivo.identity.domain.User;
import lk.lendivo.inspection.domain.AcknowledgementParty;
import lk.lendivo.inspection.domain.ConditionInspection;
import lk.lendivo.notification.domain.NotificationEntityType;
import lk.lendivo.notification.domain.NotificationType;
import lk.lendivo.payment.domain.PaymentPurpose;
import lk.lendivo.payment.domain.PaymentTransaction;
import lk.lendivo.pricing.domain.RentalSettlement;
import lk.lendivo.provider.domain.ProviderProfile;
import lk.lendivo.provider.domain.VerificationStatus;
import lk.lendivo.relocation.domain.RelocationOffer;
import lk.lendivo.relocation.domain.RelocationSubmission;
import lk.lendivo.reservation.domain.Reservation;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

/**
 * Central domain-level notification publisher called by existing Lendivo business services.
 * Publishes lightweight NotificationIntentEvent instances that are persisted and delivered strictly
 * AFTER_COMMIT so SMTP or notification failures can never roll back business transactions.
 */
@Service
public class WorkflowNotificationPublisher {

    private final ApplicationEventPublisher eventPublisher;

    public WorkflowNotificationPublisher(ApplicationEventPublisher eventPublisher) {
        this.eventPublisher = eventPublisher;
    }

    // ==================== A. ACCOUNT & PROVIDER ONBOARDING ====================

    public void notifyAccountRegistered(User user, RoleCode assignedRole) {
        String actionUrl = switch (assignedRole) {
            case CUSTOMER -> "/dashboard/customer";
            case SHOP_OWNER -> "/provider/onboarding";
            case INDIVIDUAL_LENDER -> "/provider/onboarding";
            case RELOCATION_SELLER -> "/provider/onboarding";
            case ADMIN -> "/dashboard/admin";
        };
        publish(NotificationIntentEvent.bothChannels(
                user.getId(),
                NotificationType.ACCOUNT_REGISTERED,
                "ACCOUNT_REGISTERED:" + user.getId(),
                "Welcome to Lendivo",
                "Your Lendivo account has been created with the "
                        + formatEnumLabel(assignedRole.name())
                        + " role. You can now sign in and access your dashboard.",
                NotificationEntityType.USER,
                user.getId(),
                actionUrl
        ));
    }

    public void notifyProviderProfileSubmitted(ProviderProfile profile) {
        String message = profile.getVerificationStatus() == VerificationStatus.NOT_REQUIRED
                ? "Your provider profile \"" + profile.getDisplayName()
                + "\" is active and ready to use on Lendivo."
                : "Your " + formatEnumLabel(profile.getProviderType().name())
                + " profile \"" + profile.getDisplayName()
                + "\" has been submitted and is pending administrator review.";

        publish(NotificationIntentEvent.bothChannels(
                profile.getUser().getId(),
                NotificationType.PROVIDER_PROFILE_SUBMITTED,
                "PROVIDER_SUBMITTED:" + profile.getId(),
                "Provider Profile Submitted",
                message,
                NotificationEntityType.PROVIDER_PROFILE,
                profile.getId(),
                "/provider/profile"
        ));
    }

    public void notifyProviderApproved(ProviderProfile profile, String verificationNote) {
        String noteSuffix = (verificationNote != null && !verificationNote.isBlank())
                ? " Reviewer note: " + verificationNote.trim()
                : "";
        publish(NotificationIntentEvent.bothChannels(
                profile.getUser().getId(),
                NotificationType.PROVIDER_APPROVED,
                "PROVIDER_APPROVED:" + profile.getId() + ":" + safeTimestamp(profile.getVerifiedAt()),
                "Provider Profile Approved",
                "Your provider profile \"" + profile.getDisplayName()
                        + "\" has been approved. You can now manage your rental operations and publish eligible listings."
                        + noteSuffix,
                NotificationEntityType.PROVIDER_PROFILE,
                profile.getId(),
                "/provider/profile"
        ));
    }

    public void notifyProviderRejected(ProviderProfile profile, String reason) {
        String reasonSuffix = (reason != null && !reason.isBlank())
                ? " Reason: " + reason.trim()
                : "";
        publish(NotificationIntentEvent.bothChannels(
                profile.getUser().getId(),
                NotificationType.PROVIDER_REJECTED,
                "PROVIDER_REJECTED:" + profile.getId() + ":" + safeTimestamp(profile.getVerifiedAt()),
                "Provider Verification Rejected",
                "Your provider profile \"" + profile.getDisplayName()
                        + "\" was not approved during administrator review." + reasonSuffix,
                NotificationEntityType.PROVIDER_PROFILE,
                profile.getId(),
                "/provider/profile"
        ));
    }

    // ==================== B. RESERVATIONS ====================

    public void notifyReservationCreated(Reservation reservation) {
        String ref = reservation.getReservationReference();
        String dates = reservation.getStartDate() + " to " + reservation.getEndDate();
        String providerName = reservation.getShop() != null
                ? reservation.getShop().getName()
                : reservation.getProviderProfile().getDisplayName();

        // Notify Customer
        publish(NotificationIntentEvent.bothChannels(
                reservation.getCustomer().getId(),
                NotificationType.RESERVATION_CREATED,
                "RESERVATION_CREATED:" + reservation.getId(),
                "Reservation Confirmed (" + ref + ")",
                "Your reservation " + ref + " with " + providerName
                        + " for " + dates + " has been created. Total rental: LKR "
                        + reservation.getTotalRentalAmount() + ".",
                NotificationEntityType.RESERVATION,
                reservation.getId(),
                "/reservations"
        ));

        // Notify Provider
        publish(NotificationIntentEvent.bothChannels(
                reservation.getProviderUser().getId(),
                NotificationType.RESERVATION_CREATED,
                "RESERVATION_CREATED:" + reservation.getId(),
                "New Rental Reservation (" + ref + ")",
                "A new reservation " + ref + " has been placed for " + dates
                        + " (" + reservation.getRentalDays() + " day(s)). Review reservation details in your provider dashboard.",
                NotificationEntityType.RESERVATION,
                reservation.getId(),
                "/provider/reservations"
        ));
    }

    public void notifyReservationCancelled(Reservation reservation, UUID cancelledByUserId, String reason) {
        String ref = reservation.getReservationReference();
        String reasonSuffix = (reason != null && !reason.isBlank())
                ? " Reason: " + reason.trim()
                : "";

        UUID customerId = reservation.getCustomer().getId();
        UUID providerId = reservation.getProviderUser().getId();

        // Notify the other relevant party (or both if cancelled by an admin)
        if (!customerId.equals(cancelledByUserId)) {
            publish(NotificationIntentEvent.bothChannels(
                    customerId,
                    NotificationType.RESERVATION_CANCELLED,
                    "RESERVATION_CANCELLED:" + reservation.getId(),
                    "Reservation Cancelled (" + ref + ")",
                    "Reservation " + ref + " (" + reservation.getStartDate() + " to "
                            + reservation.getEndDate() + ") has been cancelled." + reasonSuffix,
                    NotificationEntityType.RESERVATION,
                    reservation.getId(),
                    "/reservations"
            ));
        }

        if (!providerId.equals(cancelledByUserId)) {
            publish(NotificationIntentEvent.bothChannels(
                    providerId,
                    NotificationType.RESERVATION_CANCELLED,
                    "RESERVATION_CANCELLED:" + reservation.getId(),
                    "Reservation Cancelled (" + ref + ")",
                    "Reservation " + ref + " (" + reservation.getStartDate() + " to "
                            + reservation.getEndDate() + ") has been cancelled and reserved inventory has been released."
                            + reasonSuffix,
                    NotificationEntityType.RESERVATION,
                    reservation.getId(),
                    "/provider/reservations"
            ));
        }
    }

    // ==================== C. PAYMENTS ====================

    public void notifyPaymentPending(PaymentTransaction tx, String stageDescription) {
        String ref = tx.getReservation().getReservationReference();
        String purposeLabel = formatEnumLabel(tx.getPaymentPurpose().name());
        String amountText = tx.getCurrency() + " " + tx.getAmount();
        String actionUrl = "/reservations/" + tx.getReservation().getId() + "/payments";

        publish(NotificationIntentEvent.bothChannels(
                tx.getCustomer().getId(),
                NotificationType.PAYMENT_PENDING,
                "PAYMENT_PENDING:" + tx.getId(),
                "Payment Pending (" + ref + ")",
                "Your " + purposeLabel + " of " + amountText + " (Ref: " + tx.getInternalReference()
                        + ") is currently pending verification. " + stageDescription,
                NotificationEntityType.PAYMENT_TRANSACTION,
                tx.getId(),
                actionUrl
        ));

        if (tx.getPaymentMethod().name().equals("PAY_AT_SHOP")) {
            publish(NotificationIntentEvent.bothChannels(
                    tx.getProviderUser().getId(),
                    NotificationType.PAYMENT_PENDING,
                    "PAYMENT_PENDING:" + tx.getId(),
                    "Pay-at-Shop Payment Awaiting Confirmation (" + ref + ")",
                    "A customer selected Pay at Shop for " + purposeLabel + " (" + amountText
                            + ", Ref: " + tx.getInternalReference()
                            + "). Confirm receipt once payment is collected in person.",
                    NotificationEntityType.PAYMENT_TRANSACTION,
                    tx.getId(),
                    "/provider/payments"
            ));
        }
    }

    public void notifyPaymentSucceeded(PaymentTransaction tx) {
        String ref = tx.getReservation().getReservationReference();
        String purposeLabel = formatEnumLabel(tx.getPaymentPurpose().name());
        String amountText = tx.getCurrency() + " " + tx.getAmount();
        String paymentUrl = "/reservations/" + tx.getReservation().getId() + "/payments";

        publish(NotificationIntentEvent.bothChannels(
                tx.getCustomer().getId(),
                NotificationType.PAYMENT_SUCCEEDED,
                "PAYMENT_SUCCEEDED:" + tx.getId(),
                "Payment Verified (" + ref + ")",
                "Your " + purposeLabel + " of " + amountText + " (Ref: " + tx.getInternalReference()
                        + ") for reservation " + ref + " has been verified and recorded.",
                NotificationEntityType.PAYMENT_TRANSACTION,
                tx.getId(),
                paymentUrl
        ));

        publish(NotificationIntentEvent.bothChannels(
                tx.getProviderUser().getId(),
                NotificationType.PAYMENT_SUCCEEDED,
                "PAYMENT_SUCCEEDED:" + tx.getId(),
                "Payment Received (" + ref + ")",
                "Verified online " + purposeLabel + " of " + amountText + " (Ref: "
                        + tx.getInternalReference() + ") has been recorded for reservation " + ref + ".",
                NotificationEntityType.PAYMENT_TRANSACTION,
                tx.getId(),
                "/provider/payments"
        ));

        if (tx.getPaymentPurpose() == PaymentPurpose.FINAL_SETTLEMENT) {
            notifyFinalSettlementPaymentCompleted(tx);
        }
    }

    public void notifyPaymentFailed(PaymentTransaction tx, String safeReason) {
        String ref = tx.getReservation().getReservationReference();
        String purposeLabel = formatEnumLabel(tx.getPaymentPurpose().name());
        String amountText = tx.getCurrency() + " " + tx.getAmount();
        String reasonSuffix = (safeReason != null && !safeReason.isBlank())
                ? " Details: " + safeReason.trim()
                : "";

        publish(NotificationIntentEvent.bothChannels(
                tx.getCustomer().getId(),
                NotificationType.PAYMENT_FAILED,
                "PAYMENT_FAILED:" + tx.getId() + ":" + tx.getStatus().name(),
                "Payment Unsuccessful (" + ref + ")",
                "Your " + purposeLabel + " of " + amountText + " (Ref: " + tx.getInternalReference()
                        + ") for reservation " + ref + " could not be completed ("
                        + formatEnumLabel(tx.getStatus().name()) + ")." + reasonSuffix,
                NotificationEntityType.PAYMENT_TRANSACTION,
                tx.getId(),
                "/reservations/" + tx.getReservation().getId() + "/payments"
        ));
    }

    public void notifyPayAtShopConfirmed(PaymentTransaction tx, String receiptReference) {
        String ref = tx.getReservation().getReservationReference();
        String purposeLabel = formatEnumLabel(tx.getPaymentPurpose().name());
        String amountText = tx.getCurrency() + " " + tx.getAmount();
        String receiptSuffix = (receiptReference != null && !receiptReference.isBlank())
                ? " Receipt reference: " + receiptReference.trim() + "."
                : "";

        publish(NotificationIntentEvent.bothChannels(
                tx.getCustomer().getId(),
                NotificationType.PAY_AT_SHOP_CONFIRMED,
                "PAY_AT_SHOP_CONFIRMED:" + tx.getId(),
                "Pay-at-Shop Payment Confirmed (" + ref + ")",
                "Your in-person " + purposeLabel + " of " + amountText
                        + " for reservation " + ref + " has been confirmed by the provider." + receiptSuffix,
                NotificationEntityType.PAYMENT_TRANSACTION,
                tx.getId(),
                "/reservations/" + tx.getReservation().getId() + "/payments"
        ));

        if (tx.getPaymentPurpose() == PaymentPurpose.FINAL_SETTLEMENT) {
            notifyFinalSettlementPaymentCompleted(tx);
        }
    }

    private void notifyFinalSettlementPaymentCompleted(PaymentTransaction tx) {
        String ref = tx.getReservation().getReservationReference();
        String settlementUrl = "/reservations/" + tx.getReservation().getId() + "/settlement";

        publish(NotificationIntentEvent.bothChannels(
                tx.getCustomer().getId(),
                NotificationType.SETTLEMENT_COMPLETED,
                "SETTLEMENT_PAYMENT_COMPLETED:" + tx.getId(),
                "Final Settlement Payment Completed (" + ref + ")",
                "Final settlement payment for reservation " + ref + " (" + tx.getCurrency() + " "
                        + tx.getAmount() + ") has been verified.",
                NotificationEntityType.RENTAL_SETTLEMENT,
                tx.getReservation().getId(),
                settlementUrl
        ));

        publish(NotificationIntentEvent.bothChannels(
                tx.getProviderUser().getId(),
                NotificationType.SETTLEMENT_COMPLETED,
                "SETTLEMENT_PAYMENT_COMPLETED:" + tx.getId(),
                "Final Settlement Payment Completed (" + ref + ")",
                "Final settlement payment for reservation " + ref + " (" + tx.getCurrency() + " "
                        + tx.getAmount() + ") has been recorded.",
                NotificationEntityType.RENTAL_SETTLEMENT,
                tx.getReservation().getId(),
                settlementUrl
        ));
    }

    // ==================== D. PICKUP & RETURN REMINDERS ====================

    public void notifyPickupReminder(Reservation reservation, LocalDate targetDate) {
        String ref = reservation.getReservationReference();
        String key = "REMINDER:PICKUP:" + reservation.getId() + ":" + targetDate;

        publish(NotificationIntentEvent.bothChannels(
                reservation.getCustomer().getId(),
                NotificationType.PICKUP_REMINDER,
                key,
                "Upcoming Rental Pickup Reminder (" + ref + ")",
                "Reminder: Your rental reservation " + ref + " is scheduled for pickup on "
                        + reservation.getStartDate() + ". Please review handover and inspection details before arrival.",
                NotificationEntityType.RESERVATION,
                reservation.getId(),
                "/reservations"
        ));

        publish(NotificationIntentEvent.bothChannels(
                reservation.getProviderUser().getId(),
                NotificationType.PICKUP_REMINDER,
                key,
                "Upcoming Rental Handover Reminder (" + ref + ")",
                "Reminder: Reservation " + ref + " is scheduled for customer pickup on "
                        + reservation.getStartDate() + ". Please prepare the reserved item(s) and pickup inspection.",
                NotificationEntityType.RESERVATION,
                reservation.getId(),
                "/provider/reservations"
        ));
    }

    public void notifyReturnReminder(Reservation reservation, LocalDate targetDate) {
        String ref = reservation.getReservationReference();
        String key = "REMINDER:RETURN:" + reservation.getId() + ":" + targetDate;

        publish(NotificationIntentEvent.bothChannels(
                reservation.getCustomer().getId(),
                NotificationType.RETURN_REMINDER,
                key,
                "Upcoming Rental Return Reminder (" + ref + ")",
                "Reminder: Your rental reservation " + ref + " is due for return on "
                        + reservation.getEndDate() + ". Returning on time avoids late fees.",
                NotificationEntityType.RESERVATION,
                reservation.getId(),
                "/reservations"
        ));

        publish(NotificationIntentEvent.bothChannels(
                reservation.getProviderUser().getId(),
                NotificationType.RETURN_REMINDER,
                key,
                "Upcoming Rental Return Reminder (" + ref + ")",
                "Reminder: Reservation " + ref + " is scheduled for return on "
                        + reservation.getEndDate() + ". Prepare to record the return condition inspection.",
                NotificationEntityType.RESERVATION,
                reservation.getId(),
                "/provider/reservations"
        ));
    }

    // ==================== E. INSPECTION ACKNOWLEDGEMENT ====================

    public void notifyInspectionAcknowledged(
            ConditionInspection inspection,
            AcknowledgementParty acknowledgingParty
    ) {
        Reservation reservation = inspection.getReservation();
        String ref = reservation.getReservationReference();
        String inspectionLabel = formatEnumLabel(inspection.getInspectionType().name());
        String actionUrl = "/reservations/" + reservation.getId() + "/inspections";

        UUID recipientId = acknowledgingParty == AcknowledgementParty.CUSTOMER
                ? reservation.getProviderUser().getId()
                : reservation.getCustomer().getId();
        String partyLabel = acknowledgingParty == AcknowledgementParty.CUSTOMER ? "Customer" : "Provider";

        publish(NotificationIntentEvent.bothChannels(
                recipientId,
                NotificationType.INSPECTION_ACKNOWLEDGED,
                "INSPECTION_ACK:" + inspection.getId() + ":" + acknowledgingParty.name(),
                inspectionLabel + " Inspection Acknowledged (" + ref + ")",
                partyLabel + " has acknowledged the " + inspectionLabel.toLowerCase()
                        + " condition inspection for reservation " + ref
                        + ". View the inspection summary inside Lendivo.",
                NotificationEntityType.CONDITION_INSPECTION,
                inspection.getId(),
                actionUrl
        ));
    }

    // ==================== F. RENTAL SETTLEMENT ====================

    public void notifySettlementFinalized(RentalSettlement settlement) {
        Reservation reservation = settlement.getReservation();
        String ref = reservation.getReservationReference();
        String actionUrl = "/reservations/" + reservation.getId() + "/settlement";
        String outcomeSummary = buildSettlementOutcomeSummary(settlement);

        publish(NotificationIntentEvent.bothChannels(
                reservation.getCustomer().getId(),
                NotificationType.SETTLEMENT_COMPLETED,
                "SETTLEMENT_FINALIZED:" + settlement.getId(),
                "Rental Settlement Finalized (" + ref + ")",
                "Final settlement for reservation " + ref + " has been finalized. " + outcomeSummary,
                NotificationEntityType.RENTAL_SETTLEMENT,
                settlement.getId(),
                actionUrl
        ));

        publish(NotificationIntentEvent.bothChannels(
                reservation.getProviderUser().getId(),
                NotificationType.SETTLEMENT_COMPLETED,
                "SETTLEMENT_FINALIZED:" + settlement.getId(),
                "Rental Settlement Finalized (" + ref + ")",
                "Final settlement for reservation " + ref + " has been finalized. " + outcomeSummary,
                NotificationEntityType.RENTAL_SETTLEMENT,
                settlement.getId(),
                actionUrl
        ));
    }

    // ==================== G. RELOCATION SELL-TO-SHOP ====================

    public void notifyRelocationInfoRequested(RelocationSubmission submission, String promptMessage) {
        String ref = submission.getSubmissionReference();
        String shopName = submission.getAssignedShop().getName();
        publish(NotificationIntentEvent.bothChannels(
                submission.getSellerUser().getId(),
                NotificationType.RELOCATION_INFO_REQUESTED,
                "RELOCATION_INFO_REQ:" + submission.getId() + ":" + safeTimestamp(submission.getUpdatedAt()),
                "Additional Information Requested (" + ref + ")",
                shopName + " requested additional details for your relocation item \""
                        + submission.getItemTitle() + "\" (" + ref + "): " + promptMessage,
                NotificationEntityType.RELOCATION_SUBMISSION,
                submission.getId(),
                "/relocation/submissions"
        ));
    }

    public void notifyRelocationInfoProvided(RelocationSubmission submission) {
        String ref = submission.getSubmissionReference();
        UUID shopOwnerId = submission.getAssignedShop().getProviderProfile().getUser().getId();
        publish(NotificationIntentEvent.bothChannels(
                shopOwnerId,
                NotificationType.RELOCATION_INFO_PROVIDED,
                "RELOCATION_INFO_PROV:" + submission.getId() + ":" + safeTimestamp(submission.getUpdatedAt()),
                "Relocation Seller Responded (" + ref + ")",
                "The relocation seller provided additional information for \""
                        + submission.getItemTitle() + "\" (" + ref + "). Review the updated submission.",
                NotificationEntityType.RELOCATION_SUBMISSION,
                submission.getId(),
                "/shops/relocation-reviews"
        ));
    }

    public void notifyRelocationOfferMade(RelocationSubmission submission, RelocationOffer offer) {
        String ref = submission.getSubmissionReference();
        String shopName = submission.getAssignedShop().getName();
        publish(NotificationIntentEvent.bothChannels(
                submission.getSellerUser().getId(),
                NotificationType.RELOCATION_OFFER_MADE,
                "RELOCATION_OFFER_MADE:" + offer.getId(),
                "New Shop Offer Received (" + ref + ")",
                shopName + " made an offer of " + offer.getCurrency() + " " + offer.getOfferAmount()
                        + " for \"" + submission.getItemTitle() + "\" (" + ref
                        + "). Review and accept or decline the offer in Lendivo.",
                NotificationEntityType.RELOCATION_SUBMISSION,
                submission.getId(),
                "/relocation/submissions"
        ));
    }

    public void notifyRelocationOfferAccepted(RelocationSubmission submission, RelocationOffer offer) {
        String ref = submission.getSubmissionReference();
        UUID shopOwnerId = submission.getAssignedShop().getProviderProfile().getUser().getId();
        publish(NotificationIntentEvent.bothChannels(
                shopOwnerId,
                NotificationType.RELOCATION_OFFER_ACCEPTED,
                "RELOCATION_OFFER_ACCEPTED:" + offer.getId(),
                "Relocation Offer Accepted (" + ref + ")",
                "The seller accepted your offer of " + offer.getCurrency() + " " + offer.getOfferAmount()
                        + " for \"" + submission.getItemTitle() + "\" (" + ref
                        + "). You may now confirm acquisition in Relocation Reviews.",
                NotificationEntityType.RELOCATION_SUBMISSION,
                submission.getId(),
                "/shops/relocation-reviews"
        ));
    }

    public void notifyRelocationOfferDeclined(RelocationSubmission submission, RelocationOffer offer) {
        String ref = submission.getSubmissionReference();
        UUID shopOwnerId = submission.getAssignedShop().getProviderProfile().getUser().getId();
        publish(NotificationIntentEvent.bothChannels(
                shopOwnerId,
                NotificationType.RELOCATION_OFFER_DECLINED,
                "RELOCATION_OFFER_DECLINED:" + offer.getId(),
                "Relocation Offer Declined (" + ref + ")",
                "The seller declined your offer of " + offer.getCurrency() + " " + offer.getOfferAmount()
                        + " for \"" + submission.getItemTitle() + "\" (" + ref + ").",
                NotificationEntityType.RELOCATION_SUBMISSION,
                submission.getId(),
                "/shops/relocation-reviews"
        ));
    }

    public void notifyRelocationShopAccepted(RelocationSubmission submission) {
        String ref = submission.getSubmissionReference();
        String shopName = submission.getAssignedShop().getName();
        publish(NotificationIntentEvent.bothChannels(
                submission.getSellerUser().getId(),
                NotificationType.RELOCATION_SHOP_ACCEPTED,
                "RELOCATION_SHOP_ACCEPTED:" + submission.getId(),
                "Relocation Submission Accepted (" + ref + ")",
                shopName + " confirmed acceptance of your relocation item \""
                        + submission.getItemTitle() + "\" (" + ref + ").",
                NotificationEntityType.RELOCATION_SUBMISSION,
                submission.getId(),
                "/relocation/submissions"
        ));
    }

    public void notifyRelocationRejected(RelocationSubmission submission, String reason) {
        String ref = submission.getSubmissionReference();
        String shopName = submission.getAssignedShop().getName();
        String reasonSuffix = (reason != null && !reason.isBlank())
                ? " Reason: " + reason.trim()
                : "";
        publish(NotificationIntentEvent.bothChannels(
                submission.getSellerUser().getId(),
                NotificationType.RELOCATION_REJECTED,
                "RELOCATION_REJECTED:" + submission.getId(),
                "Relocation Submission Declined (" + ref + ")",
                shopName + " was unable to accept \"" + submission.getItemTitle()
                        + "\" (" + ref + ")." + reasonSuffix,
                NotificationEntityType.RELOCATION_SUBMISSION,
                submission.getId(),
                "/relocation/submissions"
        ));
    }

    public void notifyRelocationCompleted(RelocationSubmission submission) {
        String ref = submission.getSubmissionReference();
        String shopName = submission.getAssignedShop().getName();
        publish(NotificationIntentEvent.bothChannels(
                submission.getSellerUser().getId(),
                NotificationType.RELOCATION_COMPLETED,
                "RELOCATION_COMPLETED:" + submission.getId(),
                "Relocation Handover Completed (" + ref + ")",
                "Your relocation submission \"" + submission.getItemTitle() + "\" (" + ref
                        + ") with " + shopName + " has reached completed status.",
                NotificationEntityType.RELOCATION_SUBMISSION,
                submission.getId(),
                "/relocation/submissions"
        ));
    }

    public void publish(NotificationIntentEvent event) {
        eventPublisher.publishEvent(event);
    }

    private static String buildSettlementOutcomeSummary(RentalSettlement settlement) {
        BigDecimal refundable = settlement.getFinalRefundableAmount();
        BigDecimal additionalDue = settlement.getFinalAdditionalAmountDue();
        if (additionalDue != null && additionalDue.compareTo(BigDecimal.ZERO) > 0) {
            return "Additional balance due: LKR " + additionalDue + ".";
        }
        if (refundable != null && refundable.compareTo(BigDecimal.ZERO) > 0) {
            return "Deposit refund due: LKR " + refundable + ".";
        }
        return "All rental charges and deposit adjustments are settled with zero balance due.";
    }

    private static String formatEnumLabel(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String lower = raw.replace('_', ' ').toLowerCase();
        return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
    }

    private static String safeTimestamp(java.time.Instant instant) {
        return instant != null ? String.valueOf(instant.toEpochMilli()) : "0";
    }
}
