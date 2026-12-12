package lk.lendivo.pricing.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lk.lendivo.catalogue.domain.RentalRateUnit;
import lk.lendivo.reservation.domain.Reservation;

@Entity
@Table(name = "reservation_charge_breakdowns")
public class ReservationChargeBreakdown {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reservation_id", nullable = false, updatable = false, unique = true)
    private Reservation reservation;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pricing_rule_id")
    private ProviderPricingRule pricingRule;

    @Column(name = "rental_duration_units", nullable = false, updatable = false)
    private int rentalDurationUnits;

    @Enumerated(EnumType.STRING)
    @Column(name = "rental_rate_unit", nullable = false, updatable = false, length = 20)
    private RentalRateUnit rentalRateUnit;

    @Column(name = "rental_subtotal", nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal rentalSubtotal;

    @Enumerated(EnumType.STRING)
    @Column(name = "advance_payment_type", nullable = false, updatable = false, length = 20)
    private AdvancePaymentType advancePaymentType;

    @Column(name = "advance_payment_value", nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal advancePaymentValue;

    @Column(name = "advance_amount_due", nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal advanceAmountDue;

    @Column(name = "remaining_pickup_amount", nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal remainingPickupAmount;

    @Column(name = "refundable_deposit", nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal refundableDeposit;

    @Column(name = "additional_charge_description", updatable = false, length = 255)
    private String additionalChargeDescription;

    @Column(name = "additional_charges_total", nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal additionalChargesTotal;

    @Column(name = "late_fee_rate_snapshot", nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal lateFeeRateSnapshot;

    @Enumerated(EnumType.STRING)
    @Column(name = "late_fee_unit_snapshot", nullable = false, updatable = false, length = 20)
    private LateFeeUnit lateFeeUnitSnapshot;

    @Column(name = "total_estimated_amount", nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal totalEstimatedAmount;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ReservationChargeBreakdown() {
    }

    public ReservationChargeBreakdown(
            Reservation reservation,
            ProviderPricingRule pricingRule,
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
            BigDecimal totalEstimatedAmount
    ) {
        this.reservation = reservation;
        this.pricingRule = pricingRule;
        this.rentalDurationUnits = rentalDurationUnits;
        this.rentalRateUnit = rentalRateUnit;
        this.rentalSubtotal = rentalSubtotal;
        this.advancePaymentType = advancePaymentType;
        this.advancePaymentValue = advancePaymentValue;
        this.advanceAmountDue = advanceAmountDue;
        this.remainingPickupAmount = remainingPickupAmount;
        this.refundableDeposit = refundableDeposit;
        this.additionalChargeDescription = additionalChargeDescription;
        this.additionalChargesTotal = additionalChargesTotal;
        this.lateFeeRateSnapshot = lateFeeRateSnapshot;
        this.lateFeeUnitSnapshot = lateFeeUnitSnapshot;
        this.totalEstimatedAmount = totalEstimatedAmount;
    }

    @PrePersist
    void prePersist() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public Reservation getReservation() {
        return reservation;
    }

    public ProviderPricingRule getPricingRule() {
        return pricingRule;
    }

    public int getRentalDurationUnits() {
        return rentalDurationUnits;
    }

    public RentalRateUnit getRentalRateUnit() {
        return rentalRateUnit;
    }

    public BigDecimal getRentalSubtotal() {
        return rentalSubtotal;
    }

    public AdvancePaymentType getAdvancePaymentType() {
        return advancePaymentType;
    }

    public BigDecimal getAdvancePaymentValue() {
        return advancePaymentValue;
    }

    public BigDecimal getAdvanceAmountDue() {
        return advanceAmountDue;
    }

    public BigDecimal getRemainingPickupAmount() {
        return remainingPickupAmount;
    }

    public BigDecimal getRefundableDeposit() {
        return refundableDeposit;
    }

    public String getAdditionalChargeDescription() {
        return additionalChargeDescription;
    }

    public BigDecimal getAdditionalChargesTotal() {
        return additionalChargesTotal;
    }

    public BigDecimal getLateFeeRateSnapshot() {
        return lateFeeRateSnapshot;
    }

    public LateFeeUnit getLateFeeUnitSnapshot() {
        return lateFeeUnitSnapshot;
    }

    public BigDecimal getTotalEstimatedAmount() {
        return totalEstimatedAmount;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
