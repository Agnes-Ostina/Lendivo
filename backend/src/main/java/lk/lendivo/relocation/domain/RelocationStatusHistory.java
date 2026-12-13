package lk.lendivo.relocation.domain;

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
import java.time.Instant;
import java.util.UUID;
import lk.lendivo.identity.domain.User;

@Entity
@Table(name = "relocation_status_history")
public class RelocationStatusHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "submission_id", nullable = false, updatable = false)
    private RelocationSubmission submission;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_status", updatable = false, length = 40)
    private RelocationSubmissionStatus previousStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_status", nullable = false, updatable = false, length = 40)
    private RelocationSubmissionStatus newStatus;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "changed_by_user_id", nullable = false, updatable = false)
    private User changedByUser;

    @Column(name = "note", updatable = false, length = 1500)
    private String note;

    @Column(name = "changed_at", nullable = false, updatable = false)
    private Instant changedAt;

    protected RelocationStatusHistory() {
    }

    public RelocationStatusHistory(
            RelocationSubmission submission,
            RelocationSubmissionStatus previousStatus,
            RelocationSubmissionStatus newStatus,
            User changedByUser,
            String note
    ) {
        this.submission = submission;
        this.previousStatus = previousStatus;
        this.newStatus = newStatus;
        this.changedByUser = changedByUser;
        this.note = note;
    }

    @PrePersist
    void prePersist() {
        if (this.changedAt == null) {
            this.changedAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public RelocationSubmission getSubmission() {
        return submission;
    }

    public RelocationSubmissionStatus getPreviousStatus() {
        return previousStatus;
    }

    public RelocationSubmissionStatus getNewStatus() {
        return newStatus;
    }

    public User getChangedByUser() {
        return changedByUser;
    }

    public String getNote() {
        return note;
    }

    public Instant getChangedAt() {
        return changedAt;
    }
}
