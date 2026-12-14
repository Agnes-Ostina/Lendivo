package lk.lendivo.notification.web;

import java.util.UUID;
import lk.lendivo.identity.security.AuthenticatedUserPrincipal;
import lk.lendivo.notification.service.NotificationService;
import lk.lendivo.notification.web.dto.MarkAllReadResponse;
import lk.lendivo.notification.web.dto.NotificationPageResponse;
import lk.lendivo.notification.web.dto.NotificationResponse;
import lk.lendivo.notification.web.dto.UnreadNotificationCountResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public NotificationPageResponse listMyNotifications(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @RequestParam(required = false) Boolean unreadOnly,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size
    ) {
        return notificationService.listMyNotifications(principal, unreadOnly, page, size);
    }

    @GetMapping("/unread-count")
    public UnreadNotificationCountResponse getUnreadCount(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal
    ) {
        return notificationService.getUnreadCount(principal);
    }

    @PatchMapping("/{notificationId}/read")
    public NotificationResponse markAsRead(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID notificationId
    ) {
        return notificationService.markAsRead(principal, notificationId);
    }

    @PatchMapping("/read-all")
    public MarkAllReadResponse markAllAsRead(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal
    ) {
        return notificationService.markAllAsRead(principal);
    }
}
