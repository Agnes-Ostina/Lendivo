package lk.lendivo.inspection.web.dto;

import java.time.Instant;
import java.util.UUID;
import lk.lendivo.inspection.domain.InspectionEvidence;

public record InspectionEvidenceResponse(
        UUID id,
        UUID inspectionId,
        String originalFilename,
        String contentType,
        long fileSize,
        String caption,
        String uploadedByName,
        String accessUrl,
        Instant uploadedAt
) {
    public static InspectionEvidenceResponse from(InspectionEvidence evidence, String accessUrl) {
        return new InspectionEvidenceResponse(
                evidence.getId(),
                evidence.getInspection().getId(),
                evidence.getOriginalFilename(),
                evidence.getContentType(),
                evidence.getFileSize(),
                evidence.getCaption(),
                evidence.getUploadedByUser().getFullName(),
                accessUrl,
                evidence.getUploadedAt()
        );
    }
}
