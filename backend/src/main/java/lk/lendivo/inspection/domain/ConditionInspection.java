package lk.lendivo.inspection.domain;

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
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.UUID;
import lk.lendivo.catalogue.domain.RentalItem;
import lk.lendivo.identity.domain.User;
import lk.lendivo.reservation.domain.Reservation;
import lk.lendivo.reservation.domain.ReservationItem;

@Entity
@Table(
        name = "condition_inspections",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_condition_inspections_res_item_type",
                        columnNames = {"reservation_id", "rental_item_id", "inspection_type"}
                )
        }
)
public class ConditionInspection {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reservation_id", nullable = false, updatable = false)
    private Reservation reservation;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reservation_item_id", nullable = false, updatable = false)
    private ReservationItem reservationItem;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "rental_item_id", nullable = false, updatable = false)
    private RentalItem rentalItem;

    @Enumerated(EnumType.STRING)
    @Column(name = "inspection_type", nullable = false, updatable = false, length = 20)
    private InspectionType inspectionType;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private InspectionStatus status = InspectionStatus.NOT_STARTED;

    @Column(name = "observed_condition", length = 1000)
    private String observedCondition;

    @Column(name = "condition_notes", length = 2000)
    private String conditionNotes;

    @Column(name = "missing_accessories", length = 1000)
    private String missingAccessories;

    @Column(name = "remarks", length = 1000)
    private String remarks;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "initiated_by_user_id", nullable = false, updatable = false)
    private User initiatedByUser;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "completed_by_user_id")
    private User completedByUser;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ConditionInspection() {
    }

    public ConditionInspection(
            Reservation reservation,
            ReservationItem reservationItem,
            RentalItem rentalItem,
            InspectionType inspectionType,
            User initiatedByUser,
            String observedCondition,
            String conditionNotes,
            String missingAccessories,
            String remarks
    ) {
        this.reservation = reservation;
        this.reservationItem = reservationItem;
        this.rentalItem = rentalItem;
        this.inspectionType = inspectionType;
        this.initiatedByUser = initiatedByUser;
        this.observedCondition = observedCondition;
        this.conditionNotes = conditionNotes;
        this.missingAccessories = missingAccessories;
        this.remarks = remarks;
        this.status = hasAnyConditionInput()
                ? InspectionStatus.IN_PROGRESS
                : InspectionStatus.NOT_STARTED;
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
            this.status = InspectionStatus.NOT_STARTED;
        }
    }

    @PreUpdate
    void preUpdate() {
        this.updatedAt = Instant.now();
    }

    public void updateDetails(
            String observedCondition,
            String conditionNotes,
            String missingAccessories,
            String remarks
    ) {
        this.observedCondition = observedCondition;
        this.conditionNotes = conditionNotes;
        this.missingAccessories = missingAccessories;
        this.remarks = remarks;
        if (this.status == InspectionStatus.NOT_STARTED && hasAnyConditionInput()) {
            this.status = InspectionStatus.IN_PROGRESS;
        }
    }

    public void markInProgress() {
        if (this.status == InspectionStatus.NOT_STARTED) {
            this.status = InspectionStatus.IN_PROGRESS;
        }
    }

    public void complete(User completedBy) {
        this.status = InspectionStatus.COMPLETED;
        this.completedByUser = completedBy;
        this.completedAt = Instant.now();
    }

    public boolean hasRequiredConditionNotes() {
        return (observedCondition != null && !observedCondition.isBlank())
                || (conditionNotes != null && !conditionNotes.isBlank());
    }

    private boolean hasAnyConditionInput() {
        return (observedCondition != null && !observedCondition.isBlank())
                || (conditionNotes != null && !conditionNotes.isBlank())
                || (missingAccessories != null && !missingAccessories.isBlank())
                || (remarks != null && !remarks.isBlank());
    }

    public UUID getId() {
        return id;
    }

    public Reservation getReservation() {
        return reservation;
    }

    public ReservationItem getReservationItem() {
        return reservationItem;
    }

    public RentalItem getRentalItem() {
        return rentalItem;
    }

    public InspectionType getInspectionType() {
        return inspectionType;
    }

    public InspectionStatus getStatus() {
        return status;
    }

    public String getObservedCondition() {
        return observedCondition;
    }

    public String getConditionNotes() {
        return conditionNotes;
    }

    public String getMissingAccessories() {
        return missingAccessories;
    }

    public String getRemarks() {
        return remarks;
    }

    public User getInitiatedByUser() {
        return initiatedByUser;
    }

    public User getCompletedByUser() {
        return completedByUser;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
