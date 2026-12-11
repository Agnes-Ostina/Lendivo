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
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lk.lendivo.catalogue.domain.RentalItem;
import lk.lendivo.catalogue.domain.RentalRateUnit;

@Entity
@Table(name = "reservation_items")
public class ReservationItem {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reservation_id", nullable = false, updatable = false)
    private Reservation reservation;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "rental_item_id", nullable = false, updatable = false)
    private RentalItem rentalItem;

    @Column(name = "item_name_snapshot", nullable = false, updatable = false, length = 150)
    private String itemNameSnapshot;

    @Column(name = "quantity", nullable = false, updatable = false)
    private int quantity;

    @Column(name = "unit_rental_rate", nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal unitRentalRate;

    @Enumerated(EnumType.STRING)
    @Column(name = "rental_rate_unit", nullable = false, updatable = false, length = 20)
    private RentalRateUnit rentalRateUnit;

    @Column(name = "deposit_per_unit", nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal depositPerUnit;

    @Column(name = "line_rental_total", nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal lineRentalTotal;

    @Column(name = "line_deposit_total", nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal lineDepositTotal;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ReservationItem() {
    }

    public ReservationItem(
            Reservation reservation,
            RentalItem rentalItem,
            String itemNameSnapshot,
            int quantity,
            BigDecimal unitRentalRate,
            RentalRateUnit rentalRateUnit,
            BigDecimal depositPerUnit,
            BigDecimal lineRentalTotal,
            BigDecimal lineDepositTotal
    ) {
        this.reservation = reservation;
        this.rentalItem = rentalItem;
        this.itemNameSnapshot = itemNameSnapshot;
        this.quantity = quantity;
        this.unitRentalRate = unitRentalRate;
        this.rentalRateUnit = rentalRateUnit;
        this.depositPerUnit = depositPerUnit;
        this.lineRentalTotal = lineRentalTotal;
        this.lineDepositTotal = lineDepositTotal;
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

    public RentalItem getRentalItem() {
        return rentalItem;
    }

    public String getItemNameSnapshot() {
        return itemNameSnapshot;
    }

    public int getQuantity() {
        return quantity;
    }

    public BigDecimal getUnitRentalRate() {
        return unitRentalRate;
    }

    public RentalRateUnit getRentalRateUnit() {
        return rentalRateUnit;
    }

    public BigDecimal getDepositPerUnit() {
        return depositPerUnit;
    }

    public BigDecimal getLineRentalTotal() {
        return lineRentalTotal;
    }

    public BigDecimal getLineDepositTotal() {
        return lineDepositTotal;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
