package lk.lendivo.pricing.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import lk.lendivo.catalogue.domain.RentalRateUnit;
import lk.lendivo.pricing.domain.AdvancePaymentType;
import lk.lendivo.pricing.exception.PricingValidationException;
import org.springframework.stereotype.Component;

/**
 * Pure monetary calculator for rental duration, subtotals, advance payments,
 * remaining pickup balances, refundable deposits, and additional charges.
 *
 * <p>Policy:
 * <ul>
 *   <li>All monetary amounts use {@link BigDecimal} with scale 2 and {@link RoundingMode#HALF_UP}.</li>
 *   <li>Partial billing periods round UP to the next whole unit (ceiling policy) and respect
 *       {@code minRentalDuration >= 1}.</li>
 *   <li>Refundable security deposits are tracked separately and never treated as rental income.</li>
 * </ul>
 */
@Component
public class RentalPricingCalculator {

    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final long SECONDS_PER_HOUR = 3600L;
    private static final long SECONDS_PER_DAY = 86_400L;
    private static final long SECONDS_PER_WEEK = 7L * SECONDS_PER_DAY;

    public int calculateBillableUnits(
            Instant startAt,
            Instant endAt,
            RentalRateUnit rateUnit,
            int minRentalDuration
    ) {
        if (startAt == null || endAt == null || !endAt.isAfter(startAt)) {
            throw new PricingValidationException(
                    "Rental end time must be strictly after start time.",
                    Map.of("endDate", "End time must be after start time.")
            );
        }
        if (rateUnit == null) {
            throw new PricingValidationException(
                    "Rental rate unit is required.",
                    Map.of("rentalRateUnit", "Rental rate unit is required.")
            );
        }
        if (minRentalDuration < 1) {
            throw new PricingValidationException(
                    "Minimum rental duration must be at least 1.",
                    Map.of("minRentalDuration", "Minimum rental duration must be at least 1.")
            );
        }

        long durationSeconds = Duration.between(startAt, endAt).getSeconds();
        long unitSeconds = switch (rateUnit) {
            case HOURLY -> SECONDS_PER_HOUR;
            case DAILY -> SECONDS_PER_DAY;
            case WEEKLY -> SECONDS_PER_WEEK;
        };

        long rawUnits = (durationSeconds + unitSeconds - 1) / unitSeconds;
        long billable = Math.max(rawUnits, minRentalDuration);
        return Math.toIntExact(billable);
    }

    public int calculateBillableUnitsFromDays(
            int rentalDays,
            RentalRateUnit rateUnit,
            int minRentalDuration
    ) {
        if (rentalDays < 1) {
            throw new PricingValidationException(
                    "Rental duration must be at least 1 day.",
                    Map.of("endDate", "Rental duration must be at least 1 day.")
            );
        }
        if (minRentalDuration < 1) {
            throw new PricingValidationException(
                    "Minimum rental duration must be at least 1.",
                    Map.of("minRentalDuration", "Minimum rental duration must be at least 1.")
            );
        }

        int rawUnits = switch (rateUnit) {
            case DAILY -> rentalDays;
            case WEEKLY -> (rentalDays + 6) / 7;
            case HOURLY -> rentalDays * 24;
        };
        return Math.max(rawUnits, minRentalDuration);
    }

    public ChargeCalculationResult calculateCharges(
            BigDecimal unitRate,
            RentalRateUnit rateUnit,
            int billableUnits,
            int quantity,
            BigDecimal depositPerUnit,
            AdvancePaymentType advanceType,
            BigDecimal advanceValue,
            BigDecimal additionalChargeAmount
    ) {
        if (unitRate == null || unitRate.compareTo(BigDecimal.ZERO) <= 0) {
            throw new PricingValidationException(
                    "Rental rate must be greater than zero.",
                    Map.of("rentalRate", "Rental rate must be greater than zero.")
            );
        }
        if (billableUnits < 1) {
            throw new PricingValidationException(
                    "Billable rental duration must be at least 1.",
                    Map.of("minRentalDuration", "Duration must be at least 1.")
            );
        }
        if (quantity < 1) {
            throw new PricingValidationException(
                    "Quantity must be at least 1.",
                    Map.of("quantity", "Quantity must be at least 1.")
            );
        }
        if (depositPerUnit == null || depositPerUnit.compareTo(BigDecimal.ZERO) < 0) {
            throw new PricingValidationException(
                    "Refundable deposit cannot be negative.",
                    Map.of("refundableDeposit", "Refundable deposit cannot be negative.")
            );
        }
        if (additionalChargeAmount == null || additionalChargeAmount.compareTo(BigDecimal.ZERO) < 0) {
            throw new PricingValidationException(
                    "Additional charge cannot be negative.",
                    Map.of("additionalChargeAmount", "Additional charge cannot be negative.")
            );
        }

        BigDecimal rentalSubtotal = unitRate
                .multiply(BigDecimal.valueOf(billableUnits))
                .multiply(BigDecimal.valueOf(quantity))
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal refundableDeposit = depositPerUnit
                .multiply(BigDecimal.valueOf(quantity))
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal additionalTotal = additionalChargeAmount.setScale(2, RoundingMode.HALF_UP);

        BigDecimal advanceDue = calculateAdvanceAmount(rentalSubtotal, advanceType, advanceValue);
        BigDecimal remainingPickup = rentalSubtotal.subtract(advanceDue).setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalEstimated = rentalSubtotal
                .add(additionalTotal)
                .add(refundableDeposit)
                .setScale(2, RoundingMode.HALF_UP);

        return new ChargeCalculationResult(
                billableUnits,
                rateUnit,
                rentalSubtotal,
                advanceDue,
                remainingPickup,
                refundableDeposit,
                additionalTotal,
                totalEstimated
        );
    }

    public BigDecimal calculateAdvanceAmount(
            BigDecimal rentalSubtotal,
            AdvancePaymentType advanceType,
            BigDecimal advanceValue
    ) {
        if (rentalSubtotal == null || rentalSubtotal.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        if (advanceType == null || advanceValue == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        if (advanceValue.compareTo(BigDecimal.ZERO) < 0) {
            throw new PricingValidationException(
                    "Advance payment value cannot be negative.",
                    Map.of("advancePaymentValue", "Advance payment value cannot be negative.")
            );
        }

        BigDecimal computed;
        if (advanceType == AdvancePaymentType.PERCENTAGE) {
            if (advanceValue.compareTo(HUNDRED) > 0) {
                throw new PricingValidationException(
                        "Advance payment percentage cannot exceed 100%.",
                        Map.of("advancePaymentValue", "Percentage must be between 0 and 100.")
                );
            }
            computed = rentalSubtotal
                    .multiply(advanceValue)
                    .divide(HUNDRED, 2, RoundingMode.HALF_UP);
        } else {
            computed = advanceValue.setScale(2, RoundingMode.HALF_UP);
        }

        // Cap advance payment at the rental subtotal so remaining pickup balance is never negative
        if (computed.compareTo(rentalSubtotal) > 0) {
            return rentalSubtotal.setScale(2, RoundingMode.HALF_UP);
        }
        return computed;
    }

    public record ChargeCalculationResult(
            int billableUnits,
            RentalRateUnit rentalRateUnit,
            BigDecimal rentalSubtotal,
            BigDecimal advanceAmountDue,
            BigDecimal remainingPickupAmount,
            BigDecimal refundableDeposit,
            BigDecimal additionalChargesTotal,
            BigDecimal totalEstimatedAmount
    ) {
    }
}
