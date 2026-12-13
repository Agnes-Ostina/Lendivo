package lk.lendivo.payment.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lk.lendivo.payment.domain.PaymentGatewayName;
import lk.lendivo.payment.domain.PaymentMethod;
import lk.lendivo.payment.domain.PaymentPurpose;
import lk.lendivo.payment.domain.PaymentStatus;
import lk.lendivo.payment.domain.PaymentTransaction;
import lk.lendivo.reservation.domain.ReservationStatus;

public record PaymentTransactionResponse(
        UUID id,
        UUID reservationId,
        String reservationReference,
        ReservationStatus reservationStatus,
        UUID chargeBreakdownId,
        UUID settlementId,
        UUID customerId,
        String customerName,
        UUID providerProfileId,
        String providerDisplayName,
        PaymentMethod paymentMethod,
        PaymentPurpose paymentPurpose,
        BigDecimal amount,
        String currency,
        String internalReference,
        String externalGatewayReference,
        PaymentStatus status,
        PaymentGatewayName gatewayName,
        String failureReason,
        Instant succeededAt,
        Instant createdAt,
        Instant updatedAt,
        List<PaymentAttemptResponse> attempts,
        PhysicalPaymentConfirmationResponse physicalConfirmation,
        List<PaymentGatewayCallbackResponse> callbacks
) {
    public static PaymentTransactionResponse from(
            PaymentTransaction tx,
            List<PaymentAttemptResponse> attempts,
            PhysicalPaymentConfirmationResponse physicalConfirmation,
            List<PaymentGatewayCallbackResponse> callbacks
    ) {
        return new PaymentTransactionResponse(
                tx.getId(),
                tx.getReservation().getId(),
                tx.getReservation().getReservationReference(),
                tx.getReservation().getStatus(),
                tx.getChargeBreakdown() != null ? tx.getChargeBreakdown().getId() : null,
                tx.getSettlement() != null ? tx.getSettlement().getId() : null,
                tx.getCustomer().getId(),
                tx.getCustomer().getFullName(),
                tx.getProviderProfile().getId(),
                tx.getProviderProfile().getDisplayName(),
                tx.getPaymentMethod(),
                tx.getPaymentPurpose(),
                tx.getAmount(),
                tx.getCurrency(),
                tx.getInternalReference(),
                tx.getExternalGatewayReference(),
                tx.getStatus(),
                tx.getGatewayName(),
                tx.getFailureReason(),
                tx.getSucceededAt(),
                tx.getCreatedAt(),
                tx.getUpdatedAt(),
                attempts,
                physicalConfirmation,
                callbacks
        );
    }
}
