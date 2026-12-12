package lk.lendivo.reservation.web.dto;

import java.time.Instant;
import java.util.UUID;
import lk.lendivo.reservation.domain.ReservationStatus;
import lk.lendivo.reservation.domain.ReservationStatusHistory;

public record ReservationStatusHistoryResponse(
        UUID id,
        ReservationStatus previousStatus,
        ReservationStatus newStatus,
        String changedByName,
        String note,
        Instant changedAt
) {
    public static ReservationStatusHistoryResponse from(ReservationStatusHistory history) {
        return new ReservationStatusHistoryResponse(
                history.getId(),
                history.getPreviousStatus(),
                history.getNewStatus(),
                history.getChangedByUser().getFullName(),
                history.getNote(),
                history.getChangedAt()
        );
    }
}
