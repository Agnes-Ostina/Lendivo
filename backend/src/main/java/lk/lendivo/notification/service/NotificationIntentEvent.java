package lk.lendivo.notification.service;

import java.util.UUID;
import lk.lendivo.notification.domain.NotificationEntityType;
import lk.lendivo.notification.domain.NotificationType;

public record NotificationIntentEvent(
        UUID recipientUserId,
        NotificationType notificationType,
        String idempotencyKey,
        String title,
        String message,
        NotificationEntityType relatedEntityType,
        UUID relatedEntityId,
        String actionUrl,
        boolean sendInApp,
        boolean sendEmail
) {
    public static NotificationIntentEvent bothChannels(
            UUID recipientUserId,
            NotificationType notificationType,
            String idempotencyKey,
            String title,
            String message,
            NotificationEntityType relatedEntityType,
            UUID relatedEntityId,
            String actionUrl
    ) {
        return new NotificationIntentEvent(
                recipientUserId,
                notificationType,
                idempotencyKey,
                title,
                message,
                relatedEntityType,
                relatedEntityId,
                actionUrl,
                true,
                true
        );
    }
}
