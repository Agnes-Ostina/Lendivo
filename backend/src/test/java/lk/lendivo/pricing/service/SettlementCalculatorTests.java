package lk.lendivo.pricing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import lk.lendivo.pricing.exception.PricingValidationException;
import lk.lendivo.reservation.domain.ReservationStatus;
import org.junit.jupiter.api.Test;

class SettlementCalculatorTests {

    private final SettlementCalculator calculator = new SettlementCalculator();

    @Test
    void computesNormalRentalWithFullDepositRefund() {
        SettlementCalculator.SettlementCalculationResult result = calculator.calculate(
                ReservationStatus.RETURNED,
                new BigDecimal("15000.00"),
                new BigDecimal("4500.00"),
                new BigDecimal("10500.00"),
                new BigDecimal("20000.00"),
                new BigDecimal("500.00"),
                BigDecimal.ZERO,
                BigDecimal.ZERO
        );

        assertThat(result.totalDeductions()).isEqualByComparingTo("0.00");
        assertThat(result.totalPayableAmount()).isEqualByComparingTo("15500.00");
        assertThat(result.amountAlreadyPaid()).isEqualByComparingTo("15500.00");
        assertThat(result.depositDeductedAmount()).isEqualByComparingTo("0.00");
        assertThat(result.finalRefundableAmount()).isEqualByComparingTo("20000.00");
        assertThat(result.finalAdditionalAmountDue()).isEqualByComparingTo("0.00");
    }

    @Test
    void computesPartialDepositRefundWithLateFeeAndDamageDeductions() {
        SettlementCalculator.SettlementCalculationResult result = calculator.calculate(
                ReservationStatus.QUALITY_TEST,
                new BigDecimal("15000.00"),
                new BigDecimal("4500.00"),
                new BigDecimal("10500.00"),
                new BigDecimal("20000.00"),
                BigDecimal.ZERO,
                new BigDecimal("3000.00"),
                new BigDecimal("4500.00")
        );

        assertThat(result.totalDeductions()).isEqualByComparingTo("7500.00");
        assertThat(result.totalPayableAmount()).isEqualByComparingTo("22500.00");
        assertThat(result.depositDeductedAmount()).isEqualByComparingTo("7500.00");
        assertThat(result.finalRefundableAmount()).isEqualByComparingTo("12500.00");
        assertThat(result.finalAdditionalAmountDue()).isEqualByComparingTo("0.00");
    }

    @Test
    void consumesFullDepositAndComputesAdditionalAmountDueWhenDeductionsExceedDeposit() {
        SettlementCalculator.SettlementCalculationResult result = calculator.calculate(
                ReservationStatus.QUALITY_TEST,
                new BigDecimal("15000.00"),
                new BigDecimal("5000.00"),
                new BigDecimal("10000.00"),
                new BigDecimal("10000.00"),
                BigDecimal.ZERO,
                new BigDecimal("4000.00"),
                new BigDecimal("9500.00")
        );

        assertThat(result.totalDeductions()).isEqualByComparingTo("13500.00");
        assertThat(result.depositDeductedAmount()).isEqualByComparingTo("10000.00");
        assertThat(result.finalRefundableAmount()).isEqualByComparingTo("0.00");
        assertThat(result.finalAdditionalAmountDue()).isEqualByComparingTo("3500.00");
    }

    @Test
    void handlesCancelledReservationAndRejectsNegativeInputs() {
        SettlementCalculator.SettlementCalculationResult cancelled = calculator.calculate(
                ReservationStatus.CANCELLED,
                new BigDecimal("10000.00"),
                new BigDecimal("3000.00"),
                new BigDecimal("7000.00"),
                new BigDecimal("5000.00"),
                BigDecimal.ZERO,
                BigDecimal.ZERO,
                BigDecimal.ZERO
        );

        assertThat(cancelled.finalRefundableAmount()).isEqualByComparingTo("0.00");
        assertThat(cancelled.finalAdditionalAmountDue()).isEqualByComparingTo("0.00");
        assertThat(cancelled.totalDeductions()).isEqualByComparingTo("0.00");

        assertThatThrownBy(() -> calculator.calculate(
                ReservationStatus.RETURNED,
                new BigDecimal("1000.00"), BigDecimal.ZERO, new BigDecimal("1000.00"),
                new BigDecimal("1000.00"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("-50.00")))
                .isInstanceOf(PricingValidationException.class);
    }
}
