package lk.lendivo.notification.service;

import java.util.UUID;
import lk.lendivo.identity.domain.User;
import lk.lendivo.identity.repository.UserRepository;
import lk.lendivo.notification.domain.NotificationChannel;
import lk.lendivo.notification.domain.NotificationDeliveryStatus;
import lk.lendivo.notification.domain.NotificationRecord;
import lk.lendivo.notification.repository.NotificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationPersistenceService {

    private static final Logger log = LoggerFactory.getLogger(NotificationPersistenceService.class);

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;

    public NotificationPersistenceService(
            NotificationRepository notificationRepository,
            UserRepository userRepository
    ) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
    }

    /**
     * Persists a single channel record in an independent transaction with idempotency protection.
     * Returns the newly created record ID, or null if a duplicate already exists or the recipient is missing.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public UUID persistIdempotently(NotificationIntentEvent event, NotificationChannel channel) {
        if (event == null || event.recipientUserId() == null) {
            return null;
        }
        if (notificationRepository.existsByIdempotencyKeyAndRecipientUserIdAndChannel(
                event.idempotencyKey(), event.recipientUserId(), channel)) {
            return null;
        }

        User recipient = userRepository.findById(event.recipientUserId()).orElse(null);
        if (recipient == null) {
            log.warn("Skipping {} notification {}: recipient user {} not found",
                    channel, event.notificationType(), event.recipientUserId());
            return null;
        }

        NotificationDeliveryStatus initialStatus = channel == NotificationChannel.IN_APP
                ? NotificationDeliveryStatus.DELIVERED
                : NotificationDeliveryStatus.PENDING;

        NotificationRecord record = new NotificationRecord(
                recipient,
                event.notificationType(),
                channel,
                truncate(event.idempotencyKey(), 200),
                truncate(event.title(), 200),
                event.message(),
                event.relatedEntityType(),
                event.relatedEntityId(),
                truncateNullable(event.actionUrl(), 300),
                initialStatus
        );

        try {
            NotificationRecord saved = notificationRepository.saveAndFlush(record);
            return saved.getId();
        } catch (DataIntegrityViolationException duplicateEx) {
            log.debug("Duplicate notification ignored for key={}, recipient={}, channel={}",
                    event.idempotencyKey(), event.recipientUserId(), channel);
            return null;
        }
    }

    private static String truncate(String value, int maxLen) {
        if (value == null) {
            return "";
        }
        String trimmed = value.trim();
        return trimmed.length() <= maxLen ? trimmed : trimmed.substring(0, maxLen);
    }

    private static String truncateNullable(String value, int maxLen) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() <= maxLen ? trimmed : trimmed.substring(0, maxLen);
    }
}
