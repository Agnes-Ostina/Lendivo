package lk.lendivo.pricing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import lk.lendivo.pricing.domain.LateFeeUnit;
import lk.lendivo.pricing.exception.PricingValidationException;
import org.junit.jupiter.api.Test;

class LateFeeCalculatorTests {

    private final LateFeeCalculator calculator = new LateFeeCalculator();

    @Test
    void returnsZeroForEarlyAndExactDeadlineReturns() {
        Instant deadline = Instant.parse("2027-03-10T10:00:00Z");

        // Early return
        LateFeeCalculator.LateFeeResult early = calculator.calculate(
                deadline, Instant.parse("2027-03-10T08:30:00Z"),
                new BigDecimal("500.00"), LateFeeUnit.HOURLY);
        assertThat(early.lateUnits()).isZero();
        assertThat(early.lateFeeAmount()).isEqualByComparingTo("0.00");

        // Exact boundary deadline
        LateFeeCalculator.LateFeeResult exact = calculator.calculate(
                deadline, deadline,
                new BigDecimal("1500.00"), LateFeeUnit.DAILY);
        assertThat(exact.lateUnits()).isZero();
        assertThat(exact.lateFeeAmount()).isEqualByComparingTo("0.00");
    }

    @Test
    void calculatesSingleMultipleAndPartialOverduePeriodsAcrossHourlyAndDailyUnits() {
        Instant deadline = Instant.parse("2027-03-10T10:00:00Z");

        // 1 minute late (hourly) -> ceiling rounds to 1 late hour
        LateFeeCalculator.LateFeeResult partialHour = calculator.calculate(
                deadline, Instant.parse("2027-03-10T10:01:00Z"),
                new BigDecimal("750.00"), LateFeeUnit.HOURLY);
        assertThat(partialHour.lateUnits()).isEqualTo(1);
        assertThat(partialHour.lateFeeAmount()).isEqualByComparingTo("750.00");

        // 2 hours 15 minutes late -> 3 late hours
        LateFeeCalculator.LateFeeResult multiHour = calculator.calculate(
                deadline, Instant.parse("2027-03-10T12:15:00Z"),
                new BigDecimal("750.00"), LateFeeUnit.HOURLY);
        assertThat(multiHour.lateUnits()).isEqualTo(3);
        assertThat(multiHour.lateFeeAmount()).isEqualByComparingTo("2250.00");

        // Daily boundary: 24h exact = 1 late day; 24h + 1s = 2 late days
        LateFeeCalculator.LateFeeResult oneDay = calculator.calculate(
                deadline, Instant.parse("2027-03-11T10:00:00Z"),
                new BigDecimal("2000.00"), LateFeeUnit.DAILY);
        assertThat(oneDay.lateUnits()).isEqualTo(1);
        assertThat(oneDay.lateFeeAmount()).isEqualByComparingTo("2000.00");

        LateFeeCalculator.LateFeeResult twoDays = calculator.calculate(
                deadline, Instant.parse("2027-03-11T10:00:01Z"),
                new BigDecimal("2000.00"), LateFeeUnit.DAILY);
        assertThat(twoDays.lateUnits()).isEqualTo(2);
        assertThat(twoDays.lateFeeAmount()).isEqualByComparingTo("4000.00");
    }

    @Test
    void rejectsMissingTimestampsOrNegativeLateFeeRates() {
        Instant deadline = Instant.parse("2027-03-10T10:00:00Z");

        assertThatThrownBy(() -> calculator.calculate(null, deadline, BigDecimal.TEN, LateFeeUnit.DAILY))
                .isInstanceOf(PricingValidationException.class);
        assertThatThrownBy(() -> calculator.calculate(deadline, null, BigDecimal.TEN, LateFeeUnit.DAILY))
                .isInstanceOf(PricingValidationException.class);
        assertThatThrownBy(() -> calculator.calculate(deadline, deadline.plusSeconds(60),
                new BigDecimal("-5.00"), LateFeeUnit.HOURLY))
                .isInstanceOf(PricingValidationException.class);
    }
}
