package lk.lendivo.pricing.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;
import lk.lendivo.pricing.exception.PricingValidationException;
import lk.lendivo.reservation.domain.ReservationStatus;
import org.springframework.stereotype.Component;

/**
 * Pure financial settlement calculator computing final payable totals, deposit deductions,
 * final refundable balance, and any additional balance still owed by the customer.
 *
 * <p>Accounting Policy:
 * <ul>
 *   <li>All amounts use {@link BigDecimal} scale 2 ({@link RoundingMode#HALF_UP}) and are guaranteed
 *       non-negative.</li>
 *   <li>For completed/active rentals ({@code RENTED}, {@code RETURNED}, {@code QUALITY_TEST},
 *       {@code FINAL_SETTLEMENT}), original rental charges, additional charges, and the refundable
 *       security deposit were collected by pickup handover. Post-rental deductions
 *       ({@code lateFees + damageDeductions}) are offset against the refundable deposit first; any
 *       remainder above the deposit becomes {@code finalAdditionalAmountDue}.</li>
 *   <li>For {@code CANCELLED} reservations (before handover per Issue #10 rules), no deposit was
 *       collected and no late/damage deductions apply; remaining balance due is {@code 0.00}.</li>
 * </ul>
 */
@Component
public class SettlementCalculator {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    public SettlementCalculationResult calculate(
            ReservationStatus reservationStatus,
            BigDecimal originalRentalAmount,
            BigDecimal advanceAmount,
            BigDecimal remainingPickupAmount,
            BigDecimal refundableDeposit,
            BigDecimal additionalChargesTotal,
            BigDecimal lateFeesTotal,
            BigDecimal damageDeductionsTotal
    ) {
        BigDecimal rental = requireNonNegative(originalRentalAmount, "originalRentalAmount");
        BigDecimal advance = requireNonNegative(advanceAmount, "advanceAmount");
        BigDecimal pickupBalance = requireNonNegative(remainingPickupAmount, "remainingPickupAmount");
        BigDecimal deposit = requireNonNegative(refundableDeposit, "refundableDeposit");
        BigDecimal additional = requireNonNegative(additionalChargesTotal, "additionalChargesTotal");
        BigDecimal lateFees = requireNonNegative(lateFeesTotal, "lateFeesTotal");
        BigDecimal damage = requireNonNegative(damageDeductionsTotal, "damageDeductionsTotal");

        if (reservationStatus == null) {
            throw new PricingValidationException(
                    "Reservation status is required for settlement calculation.",
                    Map.of("status", "Reservation status is required.")
            );
        }

        // Cancelled before handover (Issue #10 only permits cancellation in RESERVED or ADVANCE_PAID)
        if (reservationStatus == ReservationStatus.CANCELLED) {
            return new SettlementCalculationResult(
                    rental,
                    advance,
                    ZERO,
                    ZERO,
                    ZERO,
                    ZERO,
                    ZERO,
                    ZERO,
                    ZERO,
                    ZERO,
                    ZERO,
                    ZERO,
                    ZERO,
                    ZERO
            );
        }

        BigDecimal totalDeductions = lateFees.add(damage).setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalPayable = rental
                .add(additional)
                .add(lateFees)
                .add(damage)
                .setScale(2, RoundingMode.HALF_UP);

        boolean handoverCompleted = reservationStatus == ReservationStatus.RENTED
                || reservationStatus == ReservationStatus.RETURNED
                || reservationStatus == ReservationStatus.QUALITY_TEST
                || reservationStatus == ReservationStatus.FINAL_SETTLEMENT;

        BigDecimal amountAlreadyPaid;
        BigDecimal unpaidRentalCharges;
        BigDecimal depositHeld;

        if (handoverCompleted) {
            // Advance + remaining pickup + additional charges paid by handover; deposit held
            amountAlreadyPaid = rental.add(additional).setScale(2, RoundingMode.HALF_UP);
            unpaidRentalCharges = ZERO;
            depositHeld = deposit;
        } else if (reservationStatus == ReservationStatus.ADVANCE_PAID) {
            amountAlreadyPaid = advance.min(rental);
            unpaidRentalCharges = pickupBalance.add(additional).setScale(2, RoundingMode.HALF_UP);
            depositHeld = ZERO;
        } else {
            // RESERVED (before advance confirmation)
            amountAlreadyPaid = ZERO;
            unpaidRentalCharges = rental.add(additional).setScale(2, RoundingMode.HALF_UP);
            depositHeld = ZERO;
        }

        BigDecimal depositDeducted = depositHeld.min(totalDeductions).setScale(2, RoundingMode.HALF_UP);
        BigDecimal finalRefundable = depositHeld.subtract(depositDeducted).setScale(2, RoundingMode.HALF_UP);
        BigDecimal excessDeductions = totalDeductions.subtract(depositDeducted).setScale(2, RoundingMode.HALF_UP);
        BigDecimal remainingAmountDue = unpaidRentalCharges.add(excessDeductions).setScale(2, RoundingMode.HALF_UP);

        return new SettlementCalculationResult(
                rental,
                advance,
                pickupBalance,
                deposit,
                additional,
                lateFees,
                damage,
                totalDeductions,
                totalPayable,
                amountAlreadyPaid,
                remainingAmountDue,
                depositDeducted,
                finalRefundable,
                remainingAmountDue
        );
    }

    private static BigDecimal requireNonNegative(BigDecimal value, String field) {
        if (value == null || value.compareTo(BigDecimal.ZERO) < 0) {
            throw new PricingValidationException(
                    "Monetary value for '" + field + "' cannot be negative.",
                    Map.of(field, "Value must be zero or greater.")
            );
        }
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    public record SettlementCalculationResult(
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
            BigDecimal finalAdditionalAmountDue
    ) {
    }
}
