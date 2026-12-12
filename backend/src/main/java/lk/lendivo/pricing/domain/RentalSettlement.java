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
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lk.lendivo.identity.domain.User;
import lk.lendivo.reservation.domain.Reservation;

@Entity
@Table(name = "rental_settlements")
public class RentalSettlement {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reservation_id", nullable = false, updatable = false, unique = true)
    private Reservation reservation;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private SettlementStatus status = SettlementStatus.DRAFT;

    @Column(name = "agreed_return_at", nullable = false)
    private Instant agreedReturnAt;

    @Column(name = "actual_return_at")
    private Instant actualReturnAt;

    @Column(name = "original_rental_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal originalRentalAmount;

    @Column(name = "advance_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal advanceAmount;

    @Column(name = "remaining_pickup_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal remainingPickupAmount;

    @Column(name = "refundable_deposit", nullable = false, precision = 12, scale = 2)
    private BigDecimal refundableDeposit;

    @Column(name = "additional_charges_total", nullable = false, precision = 12, scale = 2)
    private BigDecimal additionalChargesTotal;

    @Column(name = "late_fees_total", nullable = false, precision = 12, scale = 2)
    private BigDecimal lateFeesTotal;

    @Column(name = "damage_deductions_total", nullable = false, precision = 12, scale = 2)
    private BigDecimal damageDeductionsTotal;

    @Column(name = "total_deductions", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalDeductions;

    @Column(name = "total_payable_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalPayableAmount;

    @Column(name = "amount_already_paid", nullable = false, precision = 12, scale = 2)
    private BigDecimal amountAlreadyPaid;

    @Column(name = "remaining_amount_due", nullable = false, precision = 12, scale = 2)
    private BigDecimal remainingAmountDue;

    @Column(name = "deposit_deducted_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal depositDeductedAmount;

    @Column(name = "final_refundable_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal finalRefundableAmount;

    @Column(name = "final_additional_amount_due", nullable = false, precision = 12, scale = 2)
    private BigDecimal finalAdditionalAmountDue;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "calculated_by_user_id", nullable = false)
    private User calculatedByUser;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "finalized_by_user_id")
    private User finalizedByUser;

    @Column(name = "finalized_at")
    private Instant finalizedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected RentalSettlement() {
    }

    public RentalSettlement(
            Reservation reservation,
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
            User calculatedByUser
    ) {
        this.reservation = reservation;
        this.status = SettlementStatus.DRAFT;
        this.agreedReturnAt = agreedReturnAt;
        this.actualReturnAt = actualReturnAt;
        this.originalRentalAmount = originalRentalAmount;
        this.advanceAmount = advanceAmount;
        this.remainingPickupAmount = remainingPickupAmount;
        this.refundableDeposit = refundableDeposit;
        this.additionalChargesTotal = additionalChargesTotal;
        this.lateFeesTotal = lateFeesTotal;
        this.damageDeductionsTotal = damageDeductionsTotal;
        this.totalDeductions = totalDeductions;
        this.totalPayableAmount = totalPayableAmount;
        this.amountAlreadyPaid = amountAlreadyPaid;
        this.remainingAmountDue = remainingAmountDue;
        this.depositDeductedAmount = depositDeductedAmount;
        this.finalRefundableAmount = finalRefundableAmount;
        this.finalAdditionalAmountDue = finalAdditionalAmountDue;
        this.calculatedByUser = calculatedByUser;
    }

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        if (this.updatedAt == null) {
            this.updatedAt = now;
        }
        if (this.status == null) {
            this.status = SettlementStatus.DRAFT;
        }
    }

    @PreUpdate
    void preUpdate() {
        this.updatedAt = Instant.now();
    }

    public void applyCalculation(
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
            User calculatedByUser
    ) {
        this.actualReturnAt = actualReturnAt;
        this.originalRentalAmount = originalRentalAmount;
        this.advanceAmount = advanceAmount;
        this.remainingPickupAmount = remainingPickupAmount;
        this.refundableDeposit = refundableDeposit;
        this.additionalChargesTotal = additionalChargesTotal;
        this.lateFeesTotal = lateFeesTotal;
        this.damageDeductionsTotal = damageDeductionsTotal;
        this.totalDeductions = totalDeductions;
        this.totalPayableAmount = totalPayableAmount;
        this.amountAlreadyPaid = amountAlreadyPaid;
        this.remainingAmountDue = remainingAmountDue;
        this.depositDeductedAmount = depositDeductedAmount;
        this.finalRefundableAmount = finalRefundableAmount;
        this.finalAdditionalAmountDue = finalAdditionalAmountDue;
        this.calculatedByUser = calculatedByUser;
    }

    public void finalizeSettlement(User finalizedByUser) {
        this.status = SettlementStatus.FINALIZED;
        this.finalizedByUser = finalizedByUser;
        this.finalizedAt = Instant.now();
    }

    public boolean isFinalized() {
        return this.status == SettlementStatus.FINALIZED;
    }

    public UUID getId() {
        return id;
    }

    public Reservation getReservation() {
        return reservation;
    }

    public SettlementStatus getStatus() {
        return status;
    }

    public Instant getAgreedReturnAt() {
        return agreedReturnAt;
    }

    public Instant getActualReturnAt() {
        return actualReturnAt;
    }

    public BigDecimal getOriginalRentalAmount() {
        return originalRentalAmount;
    }

    public BigDecimal getAdvanceAmount() {
        return advanceAmount;
    }

    public BigDecimal getRemainingPickupAmount() {
        return remainingPickupAmount;
    }

    public BigDecimal getRefundableDeposit() {
        return refundableDeposit;
    }

    public BigDecimal getAdditionalChargesTotal() {
        return additionalChargesTotal;
    }

    public BigDecimal getLateFeesTotal() {
        return lateFeesTotal;
    }

    public BigDecimal getDamageDeductionsTotal() {
        return damageDeductionsTotal;
    }

    public BigDecimal getTotalDeductions() {
        return totalDeductions;
    }

    public BigDecimal getTotalPayableAmount() {
        return totalPayableAmount;
    }

    public BigDecimal getAmountAlreadyPaid() {
        return amountAlreadyPaid;
    }

    public BigDecimal getRemainingAmountDue() {
        return remainingAmountDue;
    }

    public BigDecimal getDepositDeductedAmount() {
        return depositDeductedAmount;
    }

    public BigDecimal getFinalRefundableAmount() {
        return finalRefundableAmount;
    }

    public BigDecimal getFinalAdditionalAmountDue() {
        return finalAdditionalAmountDue;
    }

    public User getCalculatedByUser() {
        return calculatedByUser;
    }

    public User getFinalizedByUser() {
        return finalizedByUser;
    }

    public Instant getFinalizedAt() {
        return finalizedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
