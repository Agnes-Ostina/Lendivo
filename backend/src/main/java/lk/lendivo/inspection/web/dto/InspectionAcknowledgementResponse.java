package lk.lendivo.inspection.web.dto;

import java.time.Instant;
import java.util.UUID;
import lk.lendivo.inspection.domain.AcknowledgementParty;
import lk.lendivo.inspection.domain.InspectionAcknowledgement;

public record InspectionAcknowledgementResponse(
        UUID id,
        AcknowledgementParty party,
        String acknowledgedByName,
        String note,
        Instant acknowledgedAt
) {
    public static InspectionAcknowledgementResponse from(InspectionAcknowledgement ack) {
        return new InspectionAcknowledgementResponse(
                ack.getId(),
                ack.getParty(),
                ack.getAcknowledgedByUser().getFullName(),
                ack.getNote(),
                ack.getAcknowledgedAt()
        );
    }
}
