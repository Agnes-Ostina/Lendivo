package lk.lendivo.notification.web.dto;

import java.time.Instant;
import java.util.UUID;
import lk.lendivo.notification.domain.NotificationEntityType;
import lk.lendivo.notification.domain.NotificationRecord;
import lk.lendivo.notification.domain.NotificationType;

public record NotificationResponse(
        UUID id,
        NotificationType notificationType,
        String title,
        String message,
        NotificationEntityType relatedEntityType,
        UUID relatedEntityId,
        String actionUrl,
        boolean read,
        Instant readAt,
        Instant createdAt
) {
    public static NotificationResponse from(NotificationRecord record) {
        return new NotificationResponse(
                record.getId(),
                record.getNotificationType(),
                record.getTitle(),
                record.getMessage(),
                record.getRelatedEntityType(),
                record.getRelatedEntityId(),
                record.getActionUrl(),
                record.isRead(),
                record.getReadAt(),
                record.getCreatedAt()
        );
    }
}
