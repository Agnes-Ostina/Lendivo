package lk.lendivo.admin.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lk.lendivo.payment.domain.PaymentGatewayName;
import lk.lendivo.payment.domain.PaymentMethod;
import lk.lendivo.payment.domain.PaymentPurpose;
import lk.lendivo.payment.domain.PaymentStatus;
import lk.lendivo.payment.domain.PaymentTransaction;

public record AdminPaymentSummaryResponse(
        UUID id,
        String internalReference,
        String externalGatewayReference,
        UUID reservationId,
        String reservationReference,
        UUID customerId,
        String customerName,
        String providerDisplayName,
        PaymentMethod paymentMethod,
        PaymentPurpose paymentPurpose,
        PaymentGatewayName gatewayName,
        BigDecimal amount,
        String currency,
        PaymentStatus status,
        Instant succeededAt,
        Instant createdAt
) {
    public static AdminPaymentSummaryResponse from(PaymentTransaction tx) {
        return new AdminPaymentSummaryResponse(
                tx.getId(),
                tx.getInternalReference(),
                tx.getExternalGatewayReference(),
                tx.getReservation().getId(),
                tx.getReservation().getReservationReference(),
                tx.getCustomer().getId(),
                tx.getCustomer().getFullName(),
                tx.getProviderProfile().getDisplayName(),
                tx.getPaymentMethod(),
                tx.getPaymentPurpose(),
                tx.getGatewayName(),
                tx.getAmount(),
                tx.getCurrency(),
                tx.getStatus(),
                tx.getSucceededAt(),
                tx.getCreatedAt()
        );
    }
}
