package lk.lendivo.relocation.web.dto;

import lk.lendivo.catalogue.web.dto.RentalItemResponse;

public record InventoryConversionResponse(
        RelocationSubmissionDetailResponse submission,
        RentalItemResponse createdRentalItem
) {
}
