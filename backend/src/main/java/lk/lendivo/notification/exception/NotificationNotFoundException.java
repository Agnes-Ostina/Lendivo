package lk.lendivo.notification.exception;

public class NotificationNotFoundException extends RuntimeException {
    public NotificationNotFoundException() {
        super("Notification was not found.");
    }
}
