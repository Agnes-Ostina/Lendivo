package lk.lendivo.payment.web.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import lk.lendivo.pricing.domain.SettlementStatus;
import lk.lendivo.reservation.domain.ReservationStatus;

public record ReservationPaymentSummaryResponse(
        UUID reservationId,
        String reservationReference,
        ReservationStatus reservationStatus,
        String currency,
        boolean onlinePaymentEnabled,
        boolean payAtShopEnabled,
        BigDecimal rentalSubtotal,
        BigDecimal refundableDeposit,
        BigDecimal advanceAmountDue,
        boolean advancePaid,
        BigDecimal remainingPickupAmount,
        boolean remainingPickupPaid,
        BigDecimal additionalChargesAmount,
        boolean additionalChargesPaid,
        SettlementStatus settlementStatus,
        BigDecimal finalAdditionalAmountDue,
        boolean finalSettlementPaid,
        BigDecimal finalRefundableAmount,
        BigDecimal totalVerifiedPaid,
        List<PaymentTransactionResponse> transactions
) {
}
