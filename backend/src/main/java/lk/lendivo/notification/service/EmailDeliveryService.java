package lk.lendivo.notification.service;

import java.util.List;
import java.util.UUID;
import lk.lendivo.notification.config.NotificationProperties;
import lk.lendivo.notification.domain.NotificationChannel;
import lk.lendivo.notification.domain.NotificationDeliveryStatus;
import lk.lendivo.notification.domain.NotificationRecord;
import lk.lendivo.notification.repository.NotificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.PageRequest;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class EmailDeliveryService {

    private static final Logger log = LoggerFactory.getLogger(EmailDeliveryService.class);
    private static final int RETRY_BATCH_SIZE = 50;

    private final NotificationRepository notificationRepository;
    private final EmailTemplateService emailTemplateService;
    private final NotificationProperties properties;
    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final TransactionTemplate requiresNewTx;

    public EmailDeliveryService(
            NotificationRepository notificationRepository,
            EmailTemplateService emailTemplateService,
            NotificationProperties properties,
            ObjectProvider<JavaMailSender> mailSenderProvider,
            PlatformTransactionManager transactionManager
    ) {
        this.notificationRepository = notificationRepository;
        this.emailTemplateService = emailTemplateService;
        this.properties = properties;
        this.mailSenderProvider = mailSenderProvider;
        this.requiresNewTx = new TransactionTemplate(transactionManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * Attempts delivery for a single persisted EMAIL outbox record under a row lock so concurrent
     * retries never send duplicate emails. Never throws out to callers.
     */
    public void attemptDelivery(UUID emailRecordId) {
        if (emailRecordId == null) {
            return;
        }
        try {
            requiresNewTx.executeWithoutResult(status -> deliverLocked(emailRecordId));
        } catch (Exception ex) {
            String safeReason = sanitizeFailureReason(ex);
            log.warn("SMTP email delivery failed for notification record {}: {}", emailRecordId, safeReason);
            try {
                requiresNewTx.executeWithoutResult(status ->
                        notificationRepository.findByIdForUpdate(emailRecordId).ifPresent(rec -> {
                            if (rec.getDeliveryStatus() != NotificationDeliveryStatus.SENT) {
                                rec.markEmailFailed(safeReason);
                                notificationRepository.saveAndFlush(rec);
                            }
                        }));
            } catch (Exception persistenceEx) {
                log.error("Failed to record email failure status for notification {}", emailRecordId, persistenceEx);
            }
        }
    }

    private void deliverLocked(UUID emailRecordId) {
        NotificationRecord record = notificationRepository.findByIdForUpdate(emailRecordId).orElse(null);
        if (record == null || record.getChannel() != NotificationChannel.EMAIL) {
            return;
        }
        if (record.getDeliveryStatus() == NotificationDeliveryStatus.SENT) {
            return;
        }
        if (record.getAttemptCount() >= properties.getMail().getMaxRetryAttempts()) {
            return;
        }

        if (!properties.getMail().isEnabled()) {
            record.markEmailSkipped("Email delivery is disabled in environment configuration (MAIL_ENABLED=false).");
            notificationRepository.saveAndFlush(record);
            return;
        }

        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null) {
            record.markEmailFailed("SMTP mail sender bean is not configured.");
            notificationRepository.saveAndFlush(record);
            log.warn("Email delivery failed for notification {}: JavaMailSender unavailable", record.getId());
            return;
        }

        String recipientEmail = record.getRecipientUser().getEmail();
        if (recipientEmail == null || recipientEmail.isBlank()) {
            record.markEmailFailed("Recipient user has no email address.");
            notificationRepository.saveAndFlush(record);
            return;
        }

        EmailTemplateService.ComposedEmail composed = emailTemplateService.compose(
                record,
                record.getRecipientUser().getFullName()
        );

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(properties.getMail().getFrom());
        message.setTo(recipientEmail);
        message.setSubject(composed.subject());
        message.setText(composed.body());

        mailSender.send(message);
        record.markEmailSent();
        notificationRepository.saveAndFlush(record);
    }

    /**
     * Retries pending or failed EMAIL outbox records that remain below the configured max attempt cap.
     * Returns the number of candidate records processed.
     */
    public int retryPendingAndFailedEmails() {
        if (!properties.getMail().isEnabled()) {
            return 0;
        }
        List<UUID> candidateIds = notificationRepository.findRetryableEmailIds(
                List.of(NotificationDeliveryStatus.PENDING, NotificationDeliveryStatus.FAILED),
                properties.getMail().getMaxRetryAttempts(),
                PageRequest.of(0, RETRY_BATCH_SIZE)
        );
        for (UUID id : candidateIds) {
            attemptDelivery(id);
        }
        return candidateIds.size();
    }

    private static String sanitizeFailureReason(Exception ex) {
        String className = ex.getClass().getSimpleName();
        String msg = ex.getMessage();
        if (msg == null || msg.isBlank()) {
            return className;
        }
        // Strip potential password/credential tokens if a driver included them
        String cleaned = msg
                .replaceAll("(?i)(password|secret|token|auth)\\s*[:=]\\s*\\S+", "$1=[REDACTED]")
                .replace('\r', ' ')
                .replace('\n', ' ')
                .trim();
        String combined = className + ": " + cleaned;
        return combined.length() > 480 ? combined.substring(0, 480) : combined;
    }
}
