package lk.lendivo.pricing.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lk.lendivo.catalogue.domain.RentalRateUnit;
import lk.lendivo.pricing.domain.AdvancePaymentType;
import lk.lendivo.pricing.domain.LateFeeUnit;
import lk.lendivo.pricing.domain.ReservationChargeBreakdown;

public record ReservationChargeBreakdownResponse(
        UUID id,
        UUID reservationId,
        String reservationReference,
        UUID pricingRuleId,
        int rentalDurationUnits,
        RentalRateUnit rentalRateUnit,
        BigDecimal rentalSubtotal,
        AdvancePaymentType advancePaymentType,
        BigDecimal advancePaymentValue,
        BigDecimal advanceAmountDue,
        BigDecimal remainingPickupAmount,
        BigDecimal refundableDeposit,
        String additionalChargeDescription,
        BigDecimal additionalChargesTotal,
        BigDecimal lateFeeRateSnapshot,
        LateFeeUnit lateFeeUnitSnapshot,
        BigDecimal totalEstimatedAmount,
        Instant createdAt
) {
    public static ReservationChargeBreakdownResponse from(ReservationChargeBreakdown b) {
        return new ReservationChargeBreakdownResponse(
                b.getId(),
                b.getReservation().getId(),
                b.getReservation().getReservationReference(),
                b.getPricingRule() != null ? b.getPricingRule().getId() : null,
                b.getRentalDurationUnits(),
                b.getRentalRateUnit(),
                b.getRentalSubtotal(),
                b.getAdvancePaymentType(),
                b.getAdvancePaymentValue(),
                b.getAdvanceAmountDue(),
                b.getRemainingPickupAmount(),
                b.getRefundableDeposit(),
                b.getAdditionalChargeDescription(),
                b.getAdditionalChargesTotal(),
                b.getLateFeeRateSnapshot(),
                b.getLateFeeUnitSnapshot(),
                b.getTotalEstimatedAmount(),
                b.getCreatedAt()
        );
    }
}
