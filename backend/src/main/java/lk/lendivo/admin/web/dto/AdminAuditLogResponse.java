package lk.lendivo.admin.web.dto;

import java.time.Instant;
import java.util.UUID;
import lk.lendivo.admin.domain.AdminActionType;
import lk.lendivo.admin.domain.AdminAuditLog;
import lk.lendivo.admin.domain.AdminTargetEntityType;

public record AdminAuditLogResponse(
        UUID id,
        UUID adminUserId,
        String adminName,
        String adminEmail,
        AdminActionType actionType,
        AdminTargetEntityType targetEntityType,
        UUID targetEntityId,
        String previousStatus,
        String newStatus,
        String reason,
        String summary,
        Instant createdAt
) {
    public static AdminAuditLogResponse from(AdminAuditLog log) {
        return new AdminAuditLogResponse(
                log.getId(),
                log.getAdminUser().getId(),
                log.getAdminUser().getFullName(),
                log.getAdminUser().getEmail(),
                log.getActionType(),
                log.getTargetEntityType(),
                log.getTargetEntityId(),
                log.getPreviousStatus(),
                log.getNewStatus(),
                log.getReason(),
                log.getSummary(),
                log.getCreatedAt()
        );
    }
}
