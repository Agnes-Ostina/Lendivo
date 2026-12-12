package lk.lendivo.pricing.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lk.lendivo.pricing.domain.SettlementLineItem;
import lk.lendivo.pricing.domain.SettlementLineType;

public record SettlementLineItemResponse(
        UUID id,
        SettlementLineType lineType,
        BigDecimal amount,
        String description,
        UUID rentalItemId,
        String rentalItemName,
        UUID inspectionId,
        String recordedByName,
        Instant recordedAt
) {
    public static SettlementLineItemResponse from(SettlementLineItem item) {
        return new SettlementLineItemResponse(
                item.getId(),
                item.getLineType(),
                item.getAmount(),
                item.getDescription(),
                item.getRentalItem() != null ? item.getRentalItem().getId() : null,
                item.getRentalItem() != null ? item.getRentalItem().getName() : null,
                item.getInspection() != null ? item.getInspection().getId() : null,
                item.getRecordedByUser().getFullName(),
                item.getRecordedAt()
        );
    }
}
