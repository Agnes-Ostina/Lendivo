package lk.lendivo.reservation.domain;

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
import lk.lendivo.catalogue.domain.RentalItemOwnerType;
import lk.lendivo.identity.domain.User;
import lk.lendivo.provider.domain.ProviderProfile;
import lk.lendivo.shop.domain.Shop;

@Entity
@Table(name = "reservations")
public class Reservation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "reservation_reference", nullable = false, updatable = false, unique = true, length = 40)
    private String reservationReference;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false, updatable = false)
    private User customer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "provider_user_id", nullable = false, updatable = false)
    private User providerUser;

    @Enumerated(EnumType.STRING)
    @Column(name = "provider_type", nullable = false, updatable = false, length = 30)
    private RentalItemOwnerType providerType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "shop_id", updatable = false)
    private Shop shop;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "provider_profile_id", nullable = false, updatable = false)
    private ProviderProfile providerProfile;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private ReservationStatus status = ReservationStatus.RESERVED;

    @Column(name = "start_date", nullable = false, updatable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false, updatable = false)
    private LocalDate endDate;

    @Column(name = "rental_days", nullable = false, updatable = false)
    private int rentalDays;

    @Column(name = "total_rental_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalRentalAmount;

    @Column(name = "total_deposit_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalDepositAmount;

    @Column(name = "notes", length = 1000)
    private String notes;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Column(name = "cancellation_reason", length = 500)
    private String cancellationReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Reservation() {
    }

    public Reservation(
            String reservationReference,
            User customer,
            User providerUser,
            RentalItemOwnerType providerType,
            Shop shop,
            ProviderProfile providerProfile,
            LocalDate startDate,
            LocalDate endDate,
            int rentalDays,
            BigDecimal totalRentalAmount,
            BigDecimal totalDepositAmount,
            String notes
    ) {
        this.reservationReference = reservationReference;
        this.customer = customer;
        this.providerUser = providerUser;
        this.providerType = providerType;
        this.shop = shop;
        this.providerProfile = providerProfile;
        this.status = ReservationStatus.RESERVED;
        this.startDate = startDate;
        this.endDate = endDate;
        this.rentalDays = rentalDays;
        this.totalRentalAmount = totalRentalAmount;
        this.totalDepositAmount = totalDepositAmount;
        this.notes = notes;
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
            this.status = ReservationStatus.RESERVED;
        }
    }

    @PreUpdate
    void preUpdate() {
        this.updatedAt = Instant.now();
    }

    public void transitionTo(ReservationStatus targetStatus) {
        this.status = targetStatus;
    }

    public void cancel(String reason) {
        this.status = ReservationStatus.CANCELLED;
        this.cancelledAt = Instant.now();
        this.cancellationReason = reason;
    }

    public UUID getId() {
        return id;
    }

    public String getReservationReference() {
        return reservationReference;
    }

    public User getCustomer() {
        return customer;
    }

    public User getProviderUser() {
        return providerUser;
    }

    public RentalItemOwnerType getProviderType() {
        return providerType;
    }

    public Shop getShop() {
        return shop;
    }

    public ProviderProfile getProviderProfile() {
        return providerProfile;
    }

    public ReservationStatus getStatus() {
        return status;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public int getRentalDays() {
        return rentalDays;
    }

    public BigDecimal getTotalRentalAmount() {
        return totalRentalAmount;
    }

    public BigDecimal getTotalDepositAmount() {
        return totalDepositAmount;
    }

    public String getNotes() {
        return notes;
    }

    public Instant getCancelledAt() {
        return cancelledAt;
    }

    public String getCancellationReason() {
        return cancellationReason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
