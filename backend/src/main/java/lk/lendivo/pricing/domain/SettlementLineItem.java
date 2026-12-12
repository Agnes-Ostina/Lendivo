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
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lk.lendivo.catalogue.domain.RentalItem;
import lk.lendivo.identity.domain.User;
import lk.lendivo.inspection.domain.ConditionInspection;

@Entity
@Table(name = "settlement_line_items")
public class SettlementLineItem {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "settlement_id", nullable = false, updatable = false)
    private RentalSettlement settlement;

    @Enumerated(EnumType.STRING)
    @Column(name = "line_type", nullable = false, updatable = false, length = 30)
    private SettlementLineType lineType;

    @Column(name = "amount", nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(name = "description", nullable = false, updatable = false, length = 500)
    private String description;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "rental_item_id", updatable = false)
    private RentalItem rentalItem;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "inspection_id", updatable = false)
    private ConditionInspection inspection;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recorded_by_user_id", nullable = false, updatable = false)
    private User recordedByUser;

    @Column(name = "recorded_at", nullable = false, updatable = false)
    private Instant recordedAt;

    protected SettlementLineItem() {
    }

    public SettlementLineItem(
            RentalSettlement settlement,
            SettlementLineType lineType,
            BigDecimal amount,
            String description,
            RentalItem rentalItem,
            ConditionInspection inspection,
            User recordedByUser
    ) {
        this.settlement = settlement;
        this.lineType = lineType;
        this.amount = amount;
        this.description = description;
        this.rentalItem = rentalItem;
        this.inspection = inspection;
        this.recordedByUser = recordedByUser;
    }

    @PrePersist
    void prePersist() {
        if (this.recordedAt == null) {
            this.recordedAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public RentalSettlement getSettlement() {
        return settlement;
    }

    public SettlementLineType getLineType() {
        return lineType;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getDescription() {
        return description;
    }

    public RentalItem getRentalItem() {
        return rentalItem;
    }

    public ConditionInspection getInspection() {
        return inspection;
    }

    public User getRecordedByUser() {
        return recordedByUser;
    }

    public Instant getRecordedAt() {
        return recordedAt;
    }
}
