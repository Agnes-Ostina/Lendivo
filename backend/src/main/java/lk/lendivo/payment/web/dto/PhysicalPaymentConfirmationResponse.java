package lk.lendivo.payment.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lk.lendivo.payment.domain.PaymentPurpose;
import lk.lendivo.payment.domain.PhysicalPaymentConfirmation;

public record PhysicalPaymentConfirmationResponse(
        UUID id,
        UUID transactionId,
        UUID reservationId,
        PaymentPurpose paymentPurpose,
        BigDecimal confirmedAmount,
        String currency,
        UUID confirmedByUserId,
        String confirmedByName,
        String receiptReference,
        String notes,
        Instant confirmedAt
) {
    public static PhysicalPaymentConfirmationResponse from(PhysicalPaymentConfirmation confirmation) {
        return new PhysicalPaymentConfirmationResponse(
                confirmation.getId(),
                confirmation.getTransaction().getId(),
                confirmation.getReservation().getId(),
                confirmation.getPaymentPurpose(),
                confirmation.getConfirmedAmount(),
                confirmation.getCurrency(),
                confirmation.getConfirmedByUser().getId(),
                confirmation.getConfirmedByUser().getFullName(),
                confirmation.getReceiptReference(),
                confirmation.getNotes(),
                confirmation.getConfirmedAt()
        );
    }
}
