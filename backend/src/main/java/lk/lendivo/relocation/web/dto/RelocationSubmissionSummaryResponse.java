package lk.lendivo.relocation.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lk.lendivo.relocation.domain.RelocationItemCondition;
import lk.lendivo.relocation.domain.RelocationSubmission;
import lk.lendivo.relocation.domain.RelocationSubmissionStatus;

public record RelocationSubmissionSummaryResponse(
        UUID id,
        String submissionReference,
        UUID assignedShopId,
        String assignedShopName,
        Long categoryId,
        String categoryName,
        String itemTitle,
        RelocationItemCondition itemCondition,
        BigDecimal expectedSellingPrice,
        String currency,
        String collectionCity,
        String sellerName,
        RelocationSubmissionStatus status,
        int imageCount,
        UUID convertedRentalItemId,
        Instant createdAt,
        Instant updatedAt
) {
    public static RelocationSubmissionSummaryResponse from(RelocationSubmission sub, int imageCount) {
        return new RelocationSubmissionSummaryResponse(
                sub.getId(),
                sub.getSubmissionReference(),
                sub.getAssignedShop().getId(),
                sub.getAssignedShop().getName(),
                sub.getCategory().getId(),
                sub.getCategory().getName(),
                sub.getItemTitle(),
                sub.getItemCondition(),
                sub.getExpectedSellingPrice(),
                sub.getCurrency(),
                sub.getCollectionCity(),
                sub.getSellerUser().getFullName(),
                sub.getStatus(),
                imageCount,
                sub.getConvertedRentalItem() != null ? sub.getConvertedRentalItem().getId() : null,
                sub.getCreatedAt(),
                sub.getUpdatedAt()
        );
    }
}
