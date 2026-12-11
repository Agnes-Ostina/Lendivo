package lk.lendivo.marketplace.web.dto;

import java.util.UUID;
import lk.lendivo.catalogue.domain.RentalItemImage;

public record MarketplaceItemImageResponse(
        UUID id,
        String originalFilename,
        int sortOrder,
        String accessUrl
) {
    public static MarketplaceItemImageResponse from(RentalItemImage image, String accessUrl) {
        return new MarketplaceItemImageResponse(
                image.getId(),
                image.getOriginalFilename(),
                image.getSortOrder(),
                accessUrl
        );
    }
}
