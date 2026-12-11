package lk.lendivo.shop.service;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Validates human-readable operating hours such as "Mon-Sat 08:30-18:00",
 * "Daily 9:00 AM - 6:00 PM", or "24/7" while rejecting invalid clock values or
 * non-schedule text.
 */
public final class OperatingHoursValidator {

    private static final Pattern TWENTY_FOUR_HOUR_RANGE = Pattern.compile(
            "(?<!\\d)(\\d{1,2}):(\\d{2})\\s*[-–to]+\\s*(\\d{1,2}):(\\d{2})(?!\\s*(?:AM|PM|am|pm)|\\d)"
    );

    private static final Pattern TWELVE_HOUR_RANGE = Pattern.compile(
            "(?i)(?<!\\d)(\\d{1,2}):(\\d{2})\\s*(AM|PM)\\s*[-–to]+\\s*(\\d{1,2}):(\\d{2})\\s*(AM|PM)"
    );

    private OperatingHoursValidator() {
    }

    public static boolean isValid(String raw) {
        if (raw == null) {
            return false;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty() || trimmed.length() > 255) {
            return false;
        }
        if (trimmed.equalsIgnoreCase("24/7")) {
            return true;
        }

        boolean matchedAnyRange = false;

        Matcher m12 = TWELVE_HOUR_RANGE.matcher(trimmed);
        while (m12.find()) {
            matchedAnyRange = true;
            int openMinutes = toMinutes12(
                    Integer.parseInt(m12.group(1)),
                    Integer.parseInt(m12.group(2)),
                    m12.group(3)
            );
            int closeMinutes = toMinutes12(
                    Integer.parseInt(m12.group(4)),
                    Integer.parseInt(m12.group(5)),
                    m12.group(6)
            );
            if (openMinutes < 0 || closeMinutes < 0 || openMinutes == closeMinutes) {
                return false;
            }
        }

        Matcher m24 = TWENTY_FOUR_HOUR_RANGE.matcher(trimmed);
        while (m24.find()) {
            matchedAnyRange = true;
            int openMinutes = toMinutes24(
                    Integer.parseInt(m24.group(1)),
                    Integer.parseInt(m24.group(2)),
                    false
            );
            int closeMinutes = toMinutes24(
                    Integer.parseInt(m24.group(3)),
                    Integer.parseInt(m24.group(4)),
                    true
            );
            if (openMinutes < 0 || closeMinutes < 0 || openMinutes == closeMinutes) {
                return false;
            }
        }

        return matchedAnyRange;
    }

    private static int toMinutes24(int hour, int minute, boolean allow2400) {
        if (minute < 0 || minute > 59) {
            return -1;
        }
        if (allow2400 && hour == 24 && minute == 0) {
            return 24 * 60;
        }
        if (hour < 0 || hour > 23) {
            return -1;
        }
        return hour * 60 + minute;
    }

    private static int toMinutes12(int hour, int minute, String meridiem) {
        if (hour < 1 || hour > 12 || minute < 0 || minute > 59) {
            return -1;
        }
        int normalizedHour = hour % 12;
        if ("PM".equals(meridiem.toUpperCase(Locale.ROOT))) {
            normalizedHour += 12;
        }
        return normalizedHour * 60 + minute;
    }
}
