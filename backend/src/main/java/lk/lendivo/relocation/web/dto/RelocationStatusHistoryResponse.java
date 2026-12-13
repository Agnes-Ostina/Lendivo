package lk.lendivo.relocation.web.dto;

import java.time.Instant;
import java.util.UUID;
import lk.lendivo.relocation.domain.RelocationStatusHistory;
import lk.lendivo.relocation.domain.RelocationSubmissionStatus;

public record RelocationStatusHistoryResponse(
        UUID id,
        RelocationSubmissionStatus previousStatus,
        RelocationSubmissionStatus newStatus,
        UUID changedByUserId,
        String changedByName,
        String note,
        Instant changedAt
) {
    public static RelocationStatusHistoryResponse from(RelocationStatusHistory entry) {
        return new RelocationStatusHistoryResponse(
                entry.getId(),
                entry.getPreviousStatus(),
                entry.getNewStatus(),
                entry.getChangedByUser().getId(),
                entry.getChangedByUser().getFullName(),
                entry.getNote(),
                entry.getChangedAt()
        );
    }
}
