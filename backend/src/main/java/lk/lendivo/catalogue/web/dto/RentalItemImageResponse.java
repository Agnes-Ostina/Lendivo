package lk.lendivo.catalogue.web.dto;

import java.time.Instant;
import java.util.UUID;
import lk.lendivo.catalogue.domain.RentalItemImage;

public record RentalItemImageResponse(
        UUID id,
        UUID rentalItemId,
        String originalFilename,
        String contentType,
        long fileSize,
        int sortOrder,
        String accessUrl,
        Instant uploadedAt
) {
    public static RentalItemImageResponse from(RentalItemImage image, String accessUrl) {
        return new RentalItemImageResponse(
                image.getId(),
                image.getRentalItem().getId(),
                image.getOriginalFilename(),
                image.getContentType(),
                image.getFileSize(),
                image.getSortOrder(),
                accessUrl,
                image.getUploadedAt()
        );
    }
}
