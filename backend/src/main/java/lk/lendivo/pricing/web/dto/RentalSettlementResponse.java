package lk.lendivo.pricing.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lk.lendivo.pricing.domain.RentalSettlement;
import lk.lendivo.pricing.domain.SettlementStatus;

public record RentalSettlementResponse(
        UUID id,
        UUID reservationId,
        String reservationReference,
        SettlementStatus status,
        Instant agreedReturnAt,
        Instant actualReturnAt,
        BigDecimal originalRentalAmount,
        BigDecimal advanceAmount,
        BigDecimal remainingPickupAmount,
        BigDecimal refundableDeposit,
        BigDecimal additionalChargesTotal,
        BigDecimal lateFeesTotal,
        BigDecimal damageDeductionsTotal,
        BigDecimal totalDeductions,
        BigDecimal totalPayableAmount,
        BigDecimal amountAlreadyPaid,
        BigDecimal remainingAmountDue,
        BigDecimal depositDeductedAmount,
        BigDecimal finalRefundableAmount,
        BigDecimal finalAdditionalAmountDue,
        String calculatedByName,
        String finalizedByName,
        Instant finalizedAt,
        List<SettlementLineItemResponse> lineItems,
        Instant createdAt,
        Instant updatedAt
) {
    public static RentalSettlementResponse from(
            RentalSettlement settlement,
            List<SettlementLineItemResponse> lineItems
    ) {
        return new RentalSettlementResponse(
                settlement.getId(),
                settlement.getReservation().getId(),
                settlement.getReservation().getReservationReference(),
                settlement.getStatus(),
                settlement.getAgreedReturnAt(),
                settlement.getActualReturnAt(),
                settlement.getOriginalRentalAmount(),
                settlement.getAdvanceAmount(),
                settlement.getRemainingPickupAmount(),
                settlement.getRefundableDeposit(),
                settlement.getAdditionalChargesTotal(),
                settlement.getLateFeesTotal(),
                settlement.getDamageDeductionsTotal(),
                settlement.getTotalDeductions(),
                settlement.getTotalPayableAmount(),
                settlement.getAmountAlreadyPaid(),
                settlement.getRemainingAmountDue(),
                settlement.getDepositDeductedAmount(),
                settlement.getFinalRefundableAmount(),
                settlement.getFinalAdditionalAmountDue(),
                settlement.getCalculatedByUser().getFullName(),
                settlement.getFinalizedByUser() != null ? settlement.getFinalizedByUser().getFullName() : null,
                settlement.getFinalizedAt(),
                lineItems,
                settlement.getCreatedAt(),
                settlement.getUpdatedAt()
        );
    }
}
