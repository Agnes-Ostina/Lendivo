package lk.lendivo.pricing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import lk.lendivo.catalogue.domain.RentalRateUnit;
import lk.lendivo.pricing.domain.AdvancePaymentType;
import lk.lendivo.pricing.exception.PricingValidationException;
import org.junit.jupiter.api.Test;

class RentalPricingCalculatorTests {

    private final RentalPricingCalculator calculator = new RentalPricingCalculator();

    @Test
    void calculatesHourlyDailyAndWeeklyDurationsWithCeilingPartialPeriodsAndMinimumDuration() {
        Instant start = Instant.parse("2027-02-01T09:00:00Z");

        // Exact 3 hours -> 3 hourly units
        assertThat(calculator.calculateBillableUnits(
                start, Instant.parse("2027-02-01T12:00:00Z"), RentalRateUnit.HOURLY, 1))
                .isEqualTo(3);

        // Partial 2h 15m -> rounds UP to 3 hours; with minDuration=4 -> enforced to 4
        assertThat(calculator.calculateBillableUnits(
                start, Instant.parse("2027-02-01T11:15:00Z"), RentalRateUnit.HOURLY, 1))
                .isEqualTo(3);
        assertThat(calculator.calculateBillableUnits(
                start, Instant.parse("2027-02-01T11:15:00Z"), RentalRateUnit.HOURLY, 4))
                .isEqualTo(4);

        // Daily: exact 2 days vs partial 2 days + 1 minute -> 3 days
        assertThat(calculator.calculateBillableUnits(
                start, Instant.parse("2027-02-03T09:00:00Z"), RentalRateUnit.DAILY, 1))
                .isEqualTo(2);
        assertThat(calculator.calculateBillableUnits(
                start, Instant.parse("2027-02-03T09:01:00Z"), RentalRateUnit.DAILY, 1))
                .isEqualTo(3);

        // Weekly: 7 days = 1 week, 8 days = 2 weeks, minDuration = 2 enforces 2 weeks for 3 days
        assertThat(calculator.calculateBillableUnitsFromDays(7, RentalRateUnit.WEEKLY, 1)).isEqualTo(1);
        assertThat(calculator.calculateBillableUnitsFromDays(8, RentalRateUnit.WEEKLY, 1)).isEqualTo(2);
        assertThat(calculator.calculateBillableUnitsFromDays(3, RentalRateUnit.WEEKLY, 2)).isEqualTo(2);
    }

    @Test
    void calculatesPercentageAndFixedAdvanceRemainingPickupDepositAdditionalChargesAndRounding() {
        // 33.33% of 1000.00 * 3 days * 1 = 3000.00 -> advance = 999.90, remaining = 2000.10
        RentalPricingCalculator.ChargeCalculationResult pctResult = calculator.calculateCharges(
                new BigDecimal("1000.00"),
                RentalRateUnit.DAILY,
                3,
                1,
                new BigDecimal("5000.00"),
                AdvancePaymentType.PERCENTAGE,
                new BigDecimal("33.33"),
                new BigDecimal("450.50")
        );

        assertThat(pctResult.rentalSubtotal()).isEqualByComparingTo("3000.00");
        assertThat(pctResult.advanceAmountDue()).isEqualByComparingTo("999.90");
        assertThat(pctResult.remainingPickupAmount()).isEqualByComparingTo("2000.10");
        assertThat(pctResult.refundableDeposit()).isEqualByComparingTo("5000.00");
        assertThat(pctResult.additionalChargesTotal()).isEqualByComparingTo("450.50");
        assertThat(pctResult.totalEstimatedAmount()).isEqualByComparingTo("8450.50");

        // Fixed advance exceeding rental subtotal is capped cleanly so remaining pickup is 0.00
        RentalPricingCalculator.ChargeCalculationResult cappedFixed = calculator.calculateCharges(
                new BigDecimal("500.00"),
                RentalRateUnit.DAILY,
                2,
                1,
                new BigDecimal("2000.00"),
                AdvancePaymentType.FIXED_AMOUNT,
                new BigDecimal("1500.00"),
                BigDecimal.ZERO
        );
        assertThat(cappedFixed.rentalSubtotal()).isEqualByComparingTo("1000.00");
        assertThat(cappedFixed.advanceAmountDue()).isEqualByComparingTo("1000.00");
        assertThat(cappedFixed.remainingPickupAmount()).isEqualByComparingTo("0.00");

        // Decimal HALF_UP rounding on 1/3 percentage (33.335% of 100.00 = 33.34)
        BigDecimal roundedAdvance = calculator.calculateAdvanceAmount(
                new BigDecimal("100.00"),
                AdvancePaymentType.PERCENTAGE,
                new BigDecimal("33.335")
        );
        assertThat(roundedAdvance).isEqualByComparingTo("33.34");
    }

    @Test
    void rejectsInvalidDurationsRatesDepositsAndAdvancePercentages() {
        Instant t = Instant.parse("2027-02-01T09:00:00Z");
        assertThatThrownBy(() -> calculator.calculateBillableUnits(t, t, RentalRateUnit.DAILY, 1))
                .isInstanceOf(PricingValidationException.class);

        assertThatThrownBy(() -> calculator.calculateCharges(
                new BigDecimal("-10.00"), RentalRateUnit.DAILY, 2, 1,
                BigDecimal.ZERO, AdvancePaymentType.PERCENTAGE, BigDecimal.ZERO, BigDecimal.ZERO))
                .isInstanceOf(PricingValidationException.class);

        assertThatThrownBy(() -> calculator.calculateCharges(
                new BigDecimal("100.00"), RentalRateUnit.DAILY, 2, 1,
                new BigDecimal("-1.00"), AdvancePaymentType.PERCENTAGE, BigDecimal.ZERO, BigDecimal.ZERO))
                .isInstanceOf(PricingValidationException.class);

        assertThatThrownBy(() -> calculator.calculateAdvanceAmount(
                new BigDecimal("1000.00"), AdvancePaymentType.PERCENTAGE, new BigDecimal("120.00")))
                .isInstanceOf(PricingValidationException.class);
    }
}
