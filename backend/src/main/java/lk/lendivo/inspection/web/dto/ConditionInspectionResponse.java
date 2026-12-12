package lk.lendivo.inspection.web.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lk.lendivo.inspection.domain.ConditionInspection;
import lk.lendivo.inspection.domain.InspectionStatus;
import lk.lendivo.inspection.domain.InspectionType;

public record ConditionInspectionResponse(
        UUID id,
        UUID reservationId,
        String reservationReference,
        UUID reservationItemId,
        UUID rentalItemId,
        String itemName,
        InspectionType inspectionType,
        InspectionStatus status,
        String observedCondition,
        String conditionNotes,
        String missingAccessories,
        String remarks,
        String initiatedByName,
        String completedByName,
        Instant completedAt,
        BaselineConditionSnapshotResponse baselineCondition,
        List<InspectionEvidenceResponse> evidence,
        InspectionAcknowledgementResponse customerAcknowledgement,
        InspectionAcknowledgementResponse providerAcknowledgement,
        Instant createdAt,
        Instant updatedAt
) {
    public static ConditionInspectionResponse from(
            ConditionInspection inspection,
            BaselineConditionSnapshotResponse baselineCondition,
            List<InspectionEvidenceResponse> evidence,
            InspectionAcknowledgementResponse customerAck,
            InspectionAcknowledgementResponse providerAck
    ) {
        return new ConditionInspectionResponse(
                inspection.getId(),
                inspection.getReservation().getId(),
                inspection.getReservation().getReservationReference(),
                inspection.getReservationItem().getId(),
                inspection.getRentalItem().getId(),
                inspection.getReservationItem().getItemNameSnapshot(),
                inspection.getInspectionType(),
                inspection.getStatus(),
                inspection.getObservedCondition(),
                inspection.getConditionNotes(),
                inspection.getMissingAccessories(),
                inspection.getRemarks(),
                inspection.getInitiatedByUser().getFullName(),
                inspection.getCompletedByUser() != null ? inspection.getCompletedByUser().getFullName() : null,
                inspection.getCompletedAt(),
                baselineCondition,
                evidence,
                customerAck,
                providerAck,
                inspection.getCreatedAt(),
                inspection.getUpdatedAt()
        );
    }
}
