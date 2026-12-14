package lk.lendivo.notification.repository;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lk.lendivo.notification.domain.NotificationChannel;
import lk.lendivo.notification.domain.NotificationDeliveryStatus;
import lk.lendivo.notification.domain.NotificationRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationRepository extends JpaRepository<NotificationRecord, UUID> {

    boolean existsByIdempotencyKeyAndRecipientUserIdAndChannel(
            String idempotencyKey,
            UUID recipientUserId,
            NotificationChannel channel
    );

    Page<NotificationRecord> findByRecipientUserIdAndChannelOrderByCreatedAtDesc(
            UUID recipientUserId,
            NotificationChannel channel,
            Pageable pageable
    );

    Page<NotificationRecord> findByRecipientUserIdAndChannelAndReadFalseOrderByCreatedAtDesc(
            UUID recipientUserId,
            NotificationChannel channel,
            Pageable pageable
    );

    long countByRecipientUserIdAndChannelAndReadFalse(
            UUID recipientUserId,
            NotificationChannel channel
    );

    @EntityGraph(attributePaths = {"recipientUser"})
    Optional<NotificationRecord> findWithRecipientById(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @EntityGraph(attributePaths = {"recipientUser"})
    @Query("SELECT n FROM NotificationRecord n WHERE n.id = :id")
    Optional<NotificationRecord> findByIdForUpdate(@Param("id") UUID id);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE NotificationRecord n
            SET n.read = true, n.readAt = :readAt, n.updatedAt = :readAt
            WHERE n.recipientUser.id = :recipientUserId
              AND n.channel = :channel
              AND n.read = false
            """)
    int markAllAsRead(
            @Param("recipientUserId") UUID recipientUserId,
            @Param("channel") NotificationChannel channel,
            @Param("readAt") Instant readAt
    );

    @Query("""
            SELECT n.id FROM NotificationRecord n
            WHERE n.channel = lk.lendivo.notification.domain.NotificationChannel.EMAIL
              AND n.deliveryStatus IN :statuses
              AND n.attemptCount < :maxAttempts
            ORDER BY n.createdAt ASC
            """)
    List<UUID> findRetryableEmailIds(
            @Param("statuses") Collection<NotificationDeliveryStatus> statuses,
            @Param("maxAttempts") int maxAttempts,
            Pageable pageable
    );

    List<NotificationRecord> findAllByRecipientUserIdAndChannelOrderByCreatedAtDesc(
            UUID recipientUserId,
            NotificationChannel channel
    );

    List<NotificationRecord> findAllByIdempotencyKeyAndRecipientUserId(
            String idempotencyKey,
            UUID recipientUserId
    );
}
