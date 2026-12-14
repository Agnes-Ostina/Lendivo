package lk.lendivo.notification.service;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import lk.lendivo.notification.config.NotificationProperties;
import lk.lendivo.reservation.domain.Reservation;
import lk.lendivo.reservation.domain.ReservationStatus;
import lk.lendivo.reservation.repository.ReservationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class ReservationReminderScheduler {

    private static final Logger log = LoggerFactory.getLogger(ReservationReminderScheduler.class);

    private static final List<ReservationStatus> PICKUP_ELIGIBLE_STATUSES = List.of(
            ReservationStatus.RESERVED,
            ReservationStatus.ADVANCE_PAID
    );

    private final ReservationRepository reservationRepository;
    private final WorkflowNotificationPublisher notificationPublisher;
    private final EmailDeliveryService emailDeliveryService;
    private final NotificationProperties properties;

    public ReservationReminderScheduler(
            ReservationRepository reservationRepository,
            WorkflowNotificationPublisher notificationPublisher,
            EmailDeliveryService emailDeliveryService,
            NotificationProperties properties
    ) {
        this.reservationRepository = reservationRepository;
        this.notificationPublisher = notificationPublisher;
        this.emailDeliveryService = emailDeliveryService;
        this.properties = properties;
    }

    @Scheduled(cron = "${lendivo.notifications.scheduler.reminder-cron:0 0 8 * * *}")
    public void scheduledUpcomingReminders() {
        if (!properties.getScheduler().isEnabled()) {
            return;
        }
        sendUpcomingReminders(LocalDate.now(ZoneOffset.UTC));
    }

    @Scheduled(fixedDelayString = "${lendivo.notifications.scheduler.email-retry-fixed-delay-ms:300000}")
    public void scheduledEmailRetry() {
        if (!properties.getScheduler().isEnabled()) {
            return;
        }
        int processed = emailDeliveryService.retryPendingAndFailedEmails();
        if (processed > 0) {
            log.info("Processed {} retryable email notification(s)", processed);
        }
    }

    /**
     * Dispatches upcoming pickup and return reminders for eligible non-cancelled reservations.
     * Safe to invoke multiple times per day because idempotency keys prevent duplicate notifications.
     */
    public ReminderDispatchSummary sendUpcomingReminders(LocalDate referenceDate) {
        LocalDate today = referenceDate != null ? referenceDate : LocalDate.now(ZoneOffset.UTC);

        LocalDate pickupWindowEnd = today.plusDays(properties.getReminders().getPickupDaysBefore());
        List<Reservation> pickupCandidates = reservationRepository
                .findByStatusInAndStartDateBetween(PICKUP_ELIGIBLE_STATUSES, today, pickupWindowEnd);

        for (Reservation reservation : pickupCandidates) {
            notificationPublisher.notifyPickupReminder(reservation, reservation.getStartDate());
        }

        LocalDate returnWindowEnd = today.plusDays(properties.getReminders().getReturnDaysBefore());
        List<Reservation> returnCandidates = reservationRepository
                .findByStatusAndEndDateBetween(ReservationStatus.RENTED, today, returnWindowEnd);

        for (Reservation reservation : returnCandidates) {
            notificationPublisher.notifyReturnReminder(reservation, reservation.getEndDate());
        }

        return new ReminderDispatchSummary(pickupCandidates.size(), returnCandidates.size());
    }

    public record ReminderDispatchSummary(int pickupRemindersProcessed, int returnRemindersProcessed) {
    }
}
