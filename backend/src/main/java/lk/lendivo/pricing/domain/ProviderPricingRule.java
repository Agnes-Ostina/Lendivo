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
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lk.lendivo.catalogue.domain.RentalRateUnit;
import lk.lendivo.provider.domain.ProviderProfile;
import lk.lendivo.shop.domain.Shop;

@Entity
@Table(name = "provider_pricing_rules")
public class ProviderPricingRule {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "provider_profile_id", nullable = false, updatable = false)
    private ProviderProfile providerProfile;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "shop_id")
    private Shop shop;

    @Column(name = "rule_name", nullable = false, length = 120)
    private String ruleName;

    @Column(name = "rental_rate", nullable = false, precision = 12, scale = 2)
    private BigDecimal rentalRate;

    @Enumerated(EnumType.STRING)
    @Column(name = "rental_rate_unit", nullable = false, length = 20)
    private RentalRateUnit rentalRateUnit;

    @Column(name = "min_rental_duration", nullable = false)
    private int minRentalDuration = 1;

    @Enumerated(EnumType.STRING)
    @Column(name = "advance_payment_type", nullable = false, length = 20)
    private AdvancePaymentType advancePaymentType = AdvancePaymentType.PERCENTAGE;

    @Column(name = "advance_payment_value", nullable = false, precision = 12, scale = 2)
    private BigDecimal advancePaymentValue = BigDecimal.ZERO;

    @Column(name = "refundable_deposit", nullable = false, precision = 12, scale = 2)
    private BigDecimal refundableDeposit = BigDecimal.ZERO;

    @Column(name = "late_fee_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal lateFeeAmount = BigDecimal.ZERO;

    @Enumerated(EnumType.STRING)
    @Column(name = "late_fee_unit", nullable = false, length = 20)
    private LateFeeUnit lateFeeUnit = LateFeeUnit.DAILY;

    @Column(name = "additional_charge_description", length = 255)
    private String additionalChargeDescription;

    @Column(name = "additional_charge_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal additionalChargeAmount = BigDecimal.ZERO;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    @Column(name = "effective_from")
    private LocalDate effectiveFrom;

    @Column(name = "effective_to")
    private LocalDate effectiveTo;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ProviderPricingRule() {
    }

    public ProviderPricingRule(
            ProviderProfile providerProfile,
            Shop shop,
            String ruleName,
            BigDecimal rentalRate,
            RentalRateUnit rentalRateUnit,
            int minRentalDuration,
            AdvancePaymentType advancePaymentType,
            BigDecimal advancePaymentValue,
            BigDecimal refundableDeposit,
            BigDecimal lateFeeAmount,
            LateFeeUnit lateFeeUnit,
            String additionalChargeDescription,
            BigDecimal additionalChargeAmount,
            LocalDate effectiveFrom,
            LocalDate effectiveTo
    ) {
        this.providerProfile = providerProfile;
        this.shop = shop;
        this.ruleName = ruleName;
        this.rentalRate = rentalRate;
        this.rentalRateUnit = rentalRateUnit;
        this.minRentalDuration = minRentalDuration;
        this.advancePaymentType = advancePaymentType;
        this.advancePaymentValue = advancePaymentValue;
        this.refundableDeposit = refundableDeposit;
        this.lateFeeAmount = lateFeeAmount;
        this.lateFeeUnit = lateFeeUnit;
        this.additionalChargeDescription = additionalChargeDescription;
        this.additionalChargeAmount = additionalChargeAmount;
        this.effectiveFrom = effectiveFrom;
        this.effectiveTo = effectiveTo;
        this.active = true;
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
    }

    @PreUpdate
    void preUpdate() {
        this.updatedAt = Instant.now();
    }

    public void updateDetails(
            Shop shop,
            String ruleName,
            BigDecimal rentalRate,
            RentalRateUnit rentalRateUnit,
            int minRentalDuration,
            AdvancePaymentType advancePaymentType,
            BigDecimal advancePaymentValue,
            BigDecimal refundableDeposit,
            BigDecimal lateFeeAmount,
            LateFeeUnit lateFeeUnit,
            String additionalChargeDescription,
            BigDecimal additionalChargeAmount,
            LocalDate effectiveFrom,
            LocalDate effectiveTo
    ) {
        this.shop = shop;
        this.ruleName = ruleName;
        this.rentalRate = rentalRate;
        this.rentalRateUnit = rentalRateUnit;
        this.minRentalDuration = minRentalDuration;
        this.advancePaymentType = advancePaymentType;
        this.advancePaymentValue = advancePaymentValue;
        this.refundableDeposit = refundableDeposit;
        this.lateFeeAmount = lateFeeAmount;
        this.lateFeeUnit = lateFeeUnit;
        this.additionalChargeDescription = additionalChargeDescription;
        this.additionalChargeAmount = additionalChargeAmount;
        this.effectiveFrom = effectiveFrom;
        this.effectiveTo = effectiveTo;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public boolean isEffectiveOn(LocalDate date) {
        if (!active) {
            return false;
        }
        if (effectiveFrom != null && date.isBefore(effectiveFrom)) {
            return false;
        }
        return effectiveTo == null || !date.isAfter(effectiveTo);
    }

    public UUID getId() {
        return id;
    }

    public ProviderProfile getProviderProfile() {
        return providerProfile;
    }

    public Shop getShop() {
        return shop;
    }

    public String getRuleName() {
        return ruleName;
    }

    public BigDecimal getRentalRate() {
        return rentalRate;
    }

    public RentalRateUnit getRentalRateUnit() {
        return rentalRateUnit;
    }

    public int getMinRentalDuration() {
        return minRentalDuration;
    }

    public AdvancePaymentType getAdvancePaymentType() {
        return advancePaymentType;
    }

    public BigDecimal getAdvancePaymentValue() {
        return advancePaymentValue;
    }

    public BigDecimal getRefundableDeposit() {
        return refundableDeposit;
    }

    public BigDecimal getLateFeeAmount() {
        return lateFeeAmount;
    }

    public LateFeeUnit getLateFeeUnit() {
        return lateFeeUnit;
    }

    public String getAdditionalChargeDescription() {
        return additionalChargeDescription;
    }

    public BigDecimal getAdditionalChargeAmount() {
        return additionalChargeAmount;
    }

    public boolean isActive() {
        return active;
    }

    public LocalDate getEffectiveFrom() {
        return effectiveFrom;
    }

    public LocalDate getEffectiveTo() {
        return effectiveTo;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
