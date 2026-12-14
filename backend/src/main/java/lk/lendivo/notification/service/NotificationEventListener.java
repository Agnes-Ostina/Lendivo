package lk.lendivo.notification.service;

import java.util.UUID;
import lk.lendivo.notification.domain.NotificationChannel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class NotificationEventListener {

    private static final Logger log = LoggerFactory.getLogger(NotificationEventListener.class);

    private final NotificationPersistenceService persistenceService;
    private final EmailDeliveryService emailDeliveryService;

    public NotificationEventListener(
            NotificationPersistenceService persistenceService,
            EmailDeliveryService emailDeliveryService
    ) {
        this.persistenceService = persistenceService;
        this.emailDeliveryService = emailDeliveryService;
    }

    /**
     * Runs strictly AFTER the originating business transaction commits (or immediately if invoked
     * outside a transaction, e.g., by a scheduled reminder batch). Any exception is caught and logged
     * so notification failures can never corrupt or roll back core business operations.
     */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onNotificationIntent(NotificationIntentEvent event) {
        if (event == null) {
            return;
        }
        try {
            if (event.sendInApp()) {
                persistenceService.persistIdempotently(event, NotificationChannel.IN_APP);
            }
            if (event.sendEmail()) {
                UUID emailRecordId = persistenceService.persistIdempotently(event, NotificationChannel.EMAIL);
                if (emailRecordId != null) {
                    emailDeliveryService.attemptDelivery(emailRecordId);
                }
            }
        } catch (Exception ex) {
            log.error("Notification handling failed for type={} key={}",
                    event.notificationType(), event.idempotencyKey(), ex);
        }
    }
}
