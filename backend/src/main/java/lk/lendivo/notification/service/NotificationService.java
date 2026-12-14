package lk.lendivo.notification.service;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import lk.lendivo.identity.domain.User;
import lk.lendivo.identity.repository.UserRepository;
import lk.lendivo.identity.security.AuthenticatedUserPrincipal;
import lk.lendivo.identity.service.InvalidCredentialsException;
import lk.lendivo.notification.domain.NotificationChannel;
import lk.lendivo.notification.domain.NotificationRecord;
import lk.lendivo.notification.exception.NotificationAccessDeniedException;
import lk.lendivo.notification.exception.NotificationNotFoundException;
import lk.lendivo.notification.exception.NotificationValidationException;
import lk.lendivo.notification.repository.NotificationRepository;
import lk.lendivo.notification.web.dto.MarkAllReadResponse;
import lk.lendivo.notification.web.dto.NotificationPageResponse;
import lk.lendivo.notification.web.dto.NotificationResponse;
import lk.lendivo.notification.web.dto.UnreadNotificationCountResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {

    public static final int DEFAULT_PAGE = 0;
    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 100;

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;

    public NotificationService(
            NotificationRepository notificationRepository,
            UserRepository userRepository
    ) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public NotificationPageResponse listMyNotifications(
            AuthenticatedUserPrincipal principal,
            Boolean unreadOnly,
            Integer rawPage,
            Integer rawSize
    ) {
        requireActiveUser(principal.userId());
        PageRequest pageable = buildPageable(rawPage, rawSize);

        Page<NotificationRecord> page = Boolean.TRUE.equals(unreadOnly)
                ? notificationRepository.findByRecipientUserIdAndChannelAndReadFalseOrderByCreatedAtDesc(
                        principal.userId(), NotificationChannel.IN_APP, pageable)
                : notificationRepository.findByRecipientUserIdAndChannelOrderByCreatedAtDesc(
                        principal.userId(), NotificationChannel.IN_APP, pageable);

        long unreadCount = notificationRepository.countByRecipientUserIdAndChannelAndReadFalse(
                principal.userId(), NotificationChannel.IN_APP);

        return NotificationPageResponse.from(page.map(NotificationResponse::from), unreadCount);
    }

    @Transactional(readOnly = true)
    public UnreadNotificationCountResponse getUnreadCount(AuthenticatedUserPrincipal principal) {
        requireActiveUser(principal.userId());
        long count = notificationRepository.countByRecipientUserIdAndChannelAndReadFalse(
                principal.userId(), NotificationChannel.IN_APP);
        return new UnreadNotificationCountResponse(count);
    }

    @Transactional
    public NotificationResponse markAsRead(
            AuthenticatedUserPrincipal principal,
            UUID notificationId
    ) {
        requireActiveUser(principal.userId());
        NotificationRecord record = notificationRepository.findWithRecipientById(notificationId)
                .filter(n -> n.getChannel() == NotificationChannel.IN_APP)
                .orElseThrow(NotificationNotFoundException::new);

        if (!record.getRecipientUser().getId().equals(principal.userId())) {
            throw new NotificationAccessDeniedException(
                    "You can only access or update your own notifications.");
        }

        record.markRead();
        NotificationRecord saved = notificationRepository.saveAndFlush(record);
        return NotificationResponse.from(saved);
    }

    @Transactional
    public MarkAllReadResponse markAllAsRead(AuthenticatedUserPrincipal principal) {
        requireActiveUser(principal.userId());
        int updated = notificationRepository.markAllAsRead(
                principal.userId(),
                NotificationChannel.IN_APP,
                Instant.now()
        );
        return new MarkAllReadResponse(updated, 0L);
    }

    private User requireActiveUser(UUID userId) {
        return userRepository.findWithRolesById(userId)
                .filter(User::isActive)
                .orElseThrow(InvalidCredentialsException::new);
    }

    private PageRequest buildPageable(Integer rawPage, Integer rawSize) {
        int page = rawPage == null ? DEFAULT_PAGE : rawPage;
        int size = rawSize == null ? DEFAULT_SIZE : rawSize;
        if (page < 0) {
            throw new NotificationValidationException(
                    "Page index must be zero or greater.",
                    Map.of("page", "Page must be >= 0.")
            );
        }
        if (size < 1 || size > MAX_SIZE) {
            throw new NotificationValidationException(
                    "Page size must be between 1 and " + MAX_SIZE + ".",
                    Map.of("size", "Size must be between 1 and " + MAX_SIZE + ".")
            );
        }
        return PageRequest.of(page, size);
    }
}
