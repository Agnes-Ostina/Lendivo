package lk.lendivo.payment.domain;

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
import java.util.UUID;
import lk.lendivo.identity.domain.User;
import lk.lendivo.pricing.domain.RentalSettlement;
import lk.lendivo.pricing.domain.ReservationChargeBreakdown;
import lk.lendivo.provider.domain.ProviderProfile;
import lk.lendivo.reservation.domain.Reservation;

@Entity
@Table(name = "payment_transactions")
public class PaymentTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reservation_id", nullable = false, updatable = false)
    private Reservation reservation;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "charge_breakdown_id", updatable = false)
    private ReservationChargeBreakdown chargeBreakdown;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "settlement_id", updatable = false)
    private RentalSettlement settlement;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false, updatable = false)
    private User customer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "provider_user_id", nullable = false, updatable = false)
    private User providerUser;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "provider_profile_id", nullable = false, updatable = false)
    private ProviderProfile providerProfile;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_method", nullable = false, updatable = false, length = 30)
    private PaymentMethod paymentMethod;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_purpose", nullable = false, updatable = false, length = 30)
    private PaymentPurpose paymentPurpose;

    @Column(name = "amount", nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(name = "currency", nullable = false, updatable = false, length = 10)
    private String currency;

    @Column(name = "internal_reference", nullable = false, updatable = false, unique = true, length = 60)
    private String internalReference;

    @Column(name = "external_gateway_reference", length = 120)
    private String externalGatewayReference;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private PaymentStatus status = PaymentStatus.PENDING;

    @Enumerated(EnumType.STRING)
    @Column(name = "gateway_name", nullable = false, updatable = false, length = 30)
    private PaymentGatewayName gatewayName;

    @Column(name = "failure_reason", length = 500)
    private String failureReason;

    @Column(name = "succeeded_at")
    private Instant succeededAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PaymentTransaction() {
    }

    public PaymentTransaction(
            Reservation reservation,
            ReservationChargeBreakdown chargeBreakdown,
            RentalSettlement settlement,
            User customer,
            User providerUser,
            ProviderProfile providerProfile,
            PaymentMethod paymentMethod,
            PaymentPurpose paymentPurpose,
            BigDecimal amount,
            String currency,
            String internalReference,
            PaymentGatewayName gatewayName
    ) {
        this.reservation = reservation;
        this.chargeBreakdown = chargeBreakdown;
        this.settlement = settlement;
        this.customer = customer;
        this.providerUser = providerUser;
        this.providerProfile = providerProfile;
        this.paymentMethod = paymentMethod;
        this.paymentPurpose = paymentPurpose;
        this.amount = amount;
        this.currency = currency;
        this.internalReference = internalReference;
        this.gatewayName = gatewayName;
        this.status = PaymentStatus.PENDING;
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
            this.status = PaymentStatus.PENDING;
        }
    }

    @PreUpdate
    void preUpdate() {
        this.updatedAt = Instant.now();
    }

    public void markSucceeded(String externalGatewayReference) {
        this.status = PaymentStatus.SUCCEEDED;
        if (externalGatewayReference != null && !externalGatewayReference.isBlank()) {
            this.externalGatewayReference = externalGatewayReference.trim();
        }
        this.failureReason = null;
        if (this.succeededAt == null) {
            this.succeededAt = Instant.now();
        }
    }

    public void markFailed(String externalGatewayReference, String reason) {
        this.status = PaymentStatus.FAILED;
        if (externalGatewayReference != null && !externalGatewayReference.isBlank()) {
            this.externalGatewayReference = externalGatewayReference.trim();
        }
        this.failureReason = reason;
    }

    public void markCancelled(String externalGatewayReference, String reason) {
        this.status = PaymentStatus.CANCELLED;
        if (externalGatewayReference != null && !externalGatewayReference.isBlank()) {
            this.externalGatewayReference = externalGatewayReference.trim();
        }
        this.failureReason = reason;
    }

    public void markChargedBack(String externalGatewayReference, String reason) {
        this.status = PaymentStatus.CHARGED_BACK;
        if (externalGatewayReference != null && !externalGatewayReference.isBlank()) {
            this.externalGatewayReference = externalGatewayReference.trim();
        }
        this.failureReason = reason;
    }

    public void recordPendingGatewayRef(String externalGatewayReference) {
        if (externalGatewayReference != null && !externalGatewayReference.isBlank()
                && this.externalGatewayReference == null) {
            this.externalGatewayReference = externalGatewayReference.trim();
        }
    }

    public UUID getId() {
        return id;
    }

    public Reservation getReservation() {
        return reservation;
    }

    public ReservationChargeBreakdown getChargeBreakdown() {
        return chargeBreakdown;
    }

    public RentalSettlement getSettlement() {
        return settlement;
    }

    public User getCustomer() {
        return customer;
    }

    public User getProviderUser() {
        return providerUser;
    }

    public ProviderProfile getProviderProfile() {
        return providerProfile;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public PaymentPurpose getPaymentPurpose() {
        return paymentPurpose;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public String getInternalReference() {
        return internalReference;
    }

    public String getExternalGatewayReference() {
        return externalGatewayReference;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public PaymentGatewayName getGatewayName() {
        return gatewayName;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public Instant getSucceededAt() {
        return succeededAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
