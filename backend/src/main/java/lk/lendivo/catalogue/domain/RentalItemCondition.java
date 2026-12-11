package lk.lendivo.catalogue.domain;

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
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "rental_item_conditions")
public class RentalItemCondition {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "rental_item_id", nullable = false, updatable = false)
    private RentalItem rentalItem;

    @Enumerated(EnumType.STRING)
    @Column(name = "record_type", nullable = false, updatable = false, length = 30)
    private ConditionRecordType recordType = ConditionRecordType.BASELINE;

    @Column(name = "pre_existing_damage", length = 1000)
    private String preExistingDamage;

    @Column(name = "wear_and_tear", length = 1000)
    private String wearAndTear;

    @Column(name = "missing_accessories", length = 1000)
    private String missingAccessories;

    @Column(name = "special_notes", length = 1000)
    private String specialNotes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected RentalItemCondition() {
    }

    public RentalItemCondition(
            RentalItem rentalItem,
            ConditionRecordType recordType,
            String preExistingDamage,
            String wearAndTear,
            String missingAccessories,
            String specialNotes
    ) {
        this.rentalItem = rentalItem;
        this.recordType = recordType;
        this.preExistingDamage = preExistingDamage;
        this.wearAndTear = wearAndTear;
        this.missingAccessories = missingAccessories;
        this.specialNotes = specialNotes;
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
        if (this.recordType == null) {
            this.recordType = ConditionRecordType.BASELINE;
        }
    }

    @PreUpdate
    void preUpdate() {
        this.updatedAt = Instant.now();
    }

    public void updateDetails(
            String preExistingDamage,
            String wearAndTear,
            String missingAccessories,
            String specialNotes
    ) {
        this.preExistingDamage = preExistingDamage;
        this.wearAndTear = wearAndTear;
        this.missingAccessories = missingAccessories;
        this.specialNotes = specialNotes;
    }

    public UUID getId() {
        return id;
    }

    public RentalItem getRentalItem() {
        return rentalItem;
    }

    public ConditionRecordType getRecordType() {
        return recordType;
    }

    public String getPreExistingDamage() {
        return preExistingDamage;
    }

    public String getWearAndTear() {
        return wearAndTear;
    }

    public String getMissingAccessories() {
        return missingAccessories;
    }

    public String getSpecialNotes() {
        return specialNotes;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
