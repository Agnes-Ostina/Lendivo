package lk.lendivo.admin.domain;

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
@Table(name = "admin_audit_logs")
public class AdminAuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "admin_user_id", nullable = false, updatable = false)
    private User adminUser;

    @Enumerated(EnumType.STRING)
    @Column(name = "action_type", nullable = false, updatable = false, length = 50)
    private AdminActionType actionType;

    @Enumerated(EnumType.STRING)
    @Column(name = "target_entity_type", nullable = false, updatable = false, length = 40)
    private AdminTargetEntityType targetEntityType;

    @Column(name = "target_entity_id", nullable = false, updatable = false)
    private UUID targetEntityId;

    @Column(name = "previous_status", updatable = false, length = 40)
    private String previousStatus;

    @Column(name = "new_status", updatable = false, length = 40)
    private String newStatus;

    @Column(name = "reason", updatable = false, length = 1000)
    private String reason;

    @Column(name = "summary", nullable = false, updatable = false, length = 500)
    private String summary;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AdminAuditLog() {
    }

    public AdminAuditLog(
            User adminUser,
            AdminActionType actionType,
            AdminTargetEntityType targetEntityType,
            UUID targetEntityId,
            String previousStatus,
            String newStatus,
            String reason,
            String summary
    ) {
        this.adminUser = adminUser;
        this.actionType = actionType;
        this.targetEntityType = targetEntityType;
        this.targetEntityId = targetEntityId;
        this.previousStatus = previousStatus;
        this.newStatus = newStatus;
        this.reason = reason;
        this.summary = summary;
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

    public User getAdminUser() {
        return adminUser;
    }

    public AdminActionType getActionType() {
        return actionType;
    }

    public AdminTargetEntityType getTargetEntityType() {
        return targetEntityType;
    }

    public UUID getTargetEntityId() {
        return targetEntityId;
    }

    public String getPreviousStatus() {
        return previousStatus;
    }

    public String getNewStatus() {
        return newStatus;
    }

    public String getReason() {
        return reason;
    }

    public String getSummary() {
        return summary;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
