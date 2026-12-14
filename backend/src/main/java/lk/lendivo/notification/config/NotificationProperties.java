package lk.lendivo.notification.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "lendivo.notifications")
public class NotificationProperties {

    private final Mail mail = new Mail();
    private final Reminders reminders = new Reminders();
    private final Scheduler scheduler = new Scheduler();

    public Mail getMail() {
        return mail;
    }

    public Reminders getReminders() {
        return reminders;
    }

    public Scheduler getScheduler() {
        return scheduler;
    }

    public static class Mail {
        private boolean enabled = false;
        private String from = "no-reply@lendivo.local";
        private String appBaseUrl = "http://localhost:5173";
        private int maxRetryAttempts = 3;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getFrom() {
            return from;
        }

        public void setFrom(String from) {
            this.from = from;
        }

        public String getAppBaseUrl() {
            return appBaseUrl;
        }

        public void setAppBaseUrl(String appBaseUrl) {
            this.appBaseUrl = appBaseUrl;
        }

        public int getMaxRetryAttempts() {
            return maxRetryAttempts;
        }

        public void setMaxRetryAttempts(int maxRetryAttempts) {
            this.maxRetryAttempts = Math.max(1, maxRetryAttempts);
        }
    }

    public static class Reminders {
        private int pickupDaysBefore = 1;
        private int returnDaysBefore = 1;

        public int getPickupDaysBefore() {
            return pickupDaysBefore;
        }

        public void setPickupDaysBefore(int pickupDaysBefore) {
            this.pickupDaysBefore = Math.max(0, pickupDaysBefore);
        }

        public int getReturnDaysBefore() {
            return returnDaysBefore;
        }

        public void setReturnDaysBefore(int returnDaysBefore) {
            this.returnDaysBefore = Math.max(0, returnDaysBefore);
        }
    }

    public static class Scheduler {
        private boolean enabled = true;
        private String reminderCron = "0 0 8 * * *";
        private long emailRetryFixedDelayMs = 300_000L;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getReminderCron() {
            return reminderCron;
        }

        public void setReminderCron(String reminderCron) {
            this.reminderCron = reminderCron;
        }

        public long getEmailRetryFixedDelayMs() {
            return emailRetryFixedDelayMs;
        }

        public void setEmailRetryFixedDelayMs(long emailRetryFixedDelayMs) {
            this.emailRetryFixedDelayMs = emailRetryFixedDelayMs;
        }
    }
}
