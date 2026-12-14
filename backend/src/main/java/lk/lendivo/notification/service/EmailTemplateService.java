package lk.lendivo.notification.service;

import lk.lendivo.notification.config.NotificationProperties;
import lk.lendivo.notification.domain.NotificationRecord;
import org.springframework.stereotype.Service;

@Service
public class EmailTemplateService {

    private final NotificationProperties properties;

    public EmailTemplateService(NotificationProperties properties) {
        this.properties = properties;
    }

    public ComposedEmail compose(NotificationRecord record, String recipientName) {
        String subject = "[Lendivo] " + sanitizeSingleLine(record.getTitle());
        String greetingName = (recipientName == null || recipientName.isBlank())
                ? "there"
                : recipientName.trim();

        StringBuilder body = new StringBuilder();
        body.append("Hello ").append(greetingName).append(",\n\n");
        body.append(record.getMessage()).append("\n\n");

        if (record.getActionUrl() != null && !record.getActionUrl().isBlank()) {
            String fullUrl = buildActionLink(record.getActionUrl());
            body.append("Open in Lendivo: ").append(fullUrl).append("\n\n");
        }

        body.append("Reference Type: ")
                .append(record.getRelatedEntityType() != null ? record.getRelatedEntityType().name() : "PLATFORM")
                .append("\n");
        body.append("Notification Type: ").append(record.getNotificationType().name()).append("\n\n");
        body.append("—\n");
        body.append("Lendivo — Multi-Vendor Rental, Resale & Relocation Marketplace\n");
        body.append("This is an automated platform notification. Please do not share passwords or payment credentials via email.");

        return new ComposedEmail(subject, body.toString());
    }

    private String buildActionLink(String relativePath) {
        String base = properties.getMail().getAppBaseUrl();
        if (base == null || base.isBlank()) {
            return relativePath;
        }
        String normalizedBase = base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
        String normalizedPath = relativePath.startsWith("/") ? relativePath : "/" + relativePath;
        return normalizedBase + normalizedPath;
    }

    private static String sanitizeSingleLine(String text) {
        if (text == null) {
            return "Notification";
        }
        return text.replace('\r', ' ').replace('\n', ' ').trim();
    }

    public record ComposedEmail(String subject, String body) {
    }
}
