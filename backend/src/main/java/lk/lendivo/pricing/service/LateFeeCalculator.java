package lk.lendivo.pricing.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import lk.lendivo.pricing.domain.LateFeeUnit;
import lk.lendivo.pricing.exception.PricingValidationException;
import org.springframework.stereotype.Component;

/**
 * Pure late-fee calculator.
 *
 * <p>Explicit Late-Fee Policy:
 * <ul>
 *   <li>No arbitrary grace period: returns at or before {@code agreedReturnAt} incur {@code 0.00}.</li>
 *   <li>Returns strictly after {@code agreedReturnAt} bill partial overdue periods using ceiling
 *       rounding (e.g., 1 minute overdue in {@link LateFeeUnit#HOURLY} counts as 1 late hour;
 *       1 minute overdue in {@link LateFeeUnit#DAILY} counts as 1 late day).</li>
 * </ul>
 */
@Component
public class LateFeeCalculator {

    private static final long SECONDS_PER_HOUR = 3600L;
    private static final long SECONDS_PER_DAY = 86_400L;

    public LateFeeResult calculate(
            Instant agreedReturnAt,
            Instant actualReturnAt,
            BigDecimal lateFeeRate,
            LateFeeUnit lateFeeUnit
    ) {
        if (agreedReturnAt == null) {
            throw new PricingValidationException(
                    "Agreed return timestamp is required.",
                    Map.of("agreedReturnAt", "Agreed return timestamp is required.")
            );
        }
        if (actualReturnAt == null) {
            throw new PricingValidationException(
                    "Actual return timestamp is required to calculate late fees.",
                    Map.of("actualReturnAt", "Actual return timestamp is required.")
            );
        }
        if (lateFeeRate == null || lateFeeRate.compareTo(BigDecimal.ZERO) < 0) {
            throw new PricingValidationException(
                    "Late fee rate cannot be negative.",
                    Map.of("lateFeeAmount", "Late fee rate cannot be negative.")
            );
        }
        if (lateFeeUnit == null) {
            throw new PricingValidationException(
                    "Late fee calculation unit is required.",
                    Map.of("lateFeeUnit", "Late fee unit is required.")
            );
        }

        if (!actualReturnAt.isAfter(agreedReturnAt)) {
            return new LateFeeResult(0, lateFeeUnit, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        }

        long overdueSeconds = Duration.between(agreedReturnAt, actualReturnAt).getSeconds();
        long unitSeconds = lateFeeUnit == LateFeeUnit.HOURLY ? SECONDS_PER_HOUR : SECONDS_PER_DAY;
        int billableLateUnits = Math.toIntExact((overdueSeconds + unitSeconds - 1) / unitSeconds);

        BigDecimal fee = lateFeeRate
                .multiply(BigDecimal.valueOf(billableLateUnits))
                .setScale(2, RoundingMode.HALF_UP);

        return new LateFeeResult(billableLateUnits, lateFeeUnit, fee);
    }

    public record LateFeeResult(
            int lateUnits,
            LateFeeUnit unit,
            BigDecimal lateFeeAmount
    ) {
    }
}
