package lk.lendivo.relocation.web.dto;

import java.time.Instant;
import java.util.UUID;
import lk.lendivo.relocation.domain.RelocationSubmissionImage;

public record RelocationSubmissionImageResponse(
        UUID id,
        String originalFilename,
        String contentType,
        long fileSizeBytes,
        int sortOrder,
        String accessUrl,
        Instant uploadedAt
) {
    public static RelocationSubmissionImageResponse from(RelocationSubmissionImage img, String accessUrl) {
        return new RelocationSubmissionImageResponse(
                img.getId(),
                img.getOriginalFilename(),
                img.getContentType(),
                img.getFileSizeBytes(),
                img.getSortOrder(),
                accessUrl,
                img.getUploadedAt()
        );
    }
}
