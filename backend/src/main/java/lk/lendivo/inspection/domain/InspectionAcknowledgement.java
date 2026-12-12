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
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.UUID;
import lk.lendivo.identity.domain.User;

@Entity
@Table(
        name = "inspection_acknowledgements",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_inspection_ack_inspection_party",
                        columnNames = {"inspection_id", "party"}
                )
        }
)
public class InspectionAcknowledgement {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "inspection_id", nullable = false, updatable = false)
    private ConditionInspection inspection;

    @Enumerated(EnumType.STRING)
    @Column(name = "party", nullable = false, updatable = false, length = 20)
    private AcknowledgementParty party;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "acknowledged_by_user_id", nullable = false, updatable = false)
    private User acknowledgedByUser;

    @Column(name = "note", updatable = false, length = 500)
    private String note;

    @Column(name = "acknowledged_at", nullable = false, updatable = false)
    private Instant acknowledgedAt;

    protected InspectionAcknowledgement() {
    }

    public InspectionAcknowledgement(
            ConditionInspection inspection,
            AcknowledgementParty party,
            User acknowledgedByUser,
            String note
    ) {
        this.inspection = inspection;
        this.party = party;
        this.acknowledgedByUser = acknowledgedByUser;
        this.note = note;
    }

    @PrePersist
    void prePersist() {
        if (this.acknowledgedAt == null) {
            this.acknowledgedAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public ConditionInspection getInspection() {
        return inspection;
    }

    public AcknowledgementParty getParty() {
        return party;
    }

    public User getAcknowledgedByUser() {
        return acknowledgedByUser;
    }

    public String getNote() {
        return note;
    }

    public Instant getAcknowledgedAt() {
        return acknowledgedAt;
    }
}
