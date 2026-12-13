package lk.lendivo.relocation.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lk.lendivo.relocation.domain.PreferredContactMethod;
import lk.lendivo.relocation.domain.RelocationItemCondition;
import lk.lendivo.relocation.domain.RelocationSubmission;
import lk.lendivo.relocation.domain.RelocationSubmissionStatus;

public record RelocationSubmissionDetailResponse(
        UUID id,
        String submissionReference,
        UUID sellerUserId,
        String sellerName,
        UUID assignedShopId,
        String assignedShopName,
        Long categoryId,
        String categoryName,
        String itemTitle,
        String itemDescription,
        String brandOrModel,
        RelocationItemCondition itemCondition,
        String existingDefects,
        String conditionNotes,
        BigDecimal expectedSellingPrice,
        String currency,
        String contactName,
        String contactPhone,
        PreferredContactMethod preferredContactMethod,
        String collectionAddress,
        String collectionCity,
        String collectionInstructions,
        String additionalNotes,
        String latestInfoRequest,
        String latestSellerResponse,
        RelocationSubmissionStatus status,
        boolean sellerEditable,
        boolean withdrawable,
        boolean convertibleToInventory,
        UUID convertedRentalItemId,
        String convertedRentalItemName,
        UUID convertedByUserId,
        String convertedByName,
        Instant convertedAt,
        Instant createdAt,
        Instant updatedAt,
        List<RelocationSubmissionImageResponse> images,
        List<RelocationOfferResponse> offers,
        List<RelocationReviewDecisionResponse> decisions,
        List<RelocationStatusHistoryResponse> statusHistory
) {
    public static RelocationSubmissionDetailResponse from(
            RelocationSubmission sub,
            List<RelocationSubmissionImageResponse> images,
            List<RelocationOfferResponse> offers,
            List<RelocationReviewDecisionResponse> decisions,
            List<RelocationStatusHistoryResponse> statusHistory
    ) {
        return new RelocationSubmissionDetailResponse(
                sub.getId(),
                sub.getSubmissionReference(),
                sub.getSellerUser().getId(),
                sub.getSellerUser().getFullName(),
                sub.getAssignedShop().getId(),
                sub.getAssignedShop().getName(),
                sub.getCategory().getId(),
                sub.getCategory().getName(),
                sub.getItemTitle(),
                sub.getItemDescription(),
                sub.getBrandOrModel(),
                sub.getItemCondition(),
                sub.getExistingDefects(),
                sub.getConditionNotes(),
                sub.getExpectedSellingPrice(),
                sub.getCurrency(),
                sub.getContactName(),
                sub.getContactPhone(),
                sub.getPreferredContactMethod(),
                sub.getCollectionAddress(),
                sub.getCollectionCity(),
                sub.getCollectionInstructions(),
                sub.getAdditionalNotes(),
                sub.getLatestInfoRequest(),
                sub.getLatestSellerResponse(),
                sub.getStatus(),
                sub.getStatus().isSellerEditable(),
                sub.getStatus().isWithdrawable(),
                sub.getStatus() == RelocationSubmissionStatus.SHOP_ACCEPTED
                        && sub.getConvertedRentalItem() == null,
                sub.getConvertedRentalItem() != null ? sub.getConvertedRentalItem().getId() : null,
                sub.getConvertedRentalItem() != null ? sub.getConvertedRentalItem().getName() : null,
                sub.getConvertedByUser() != null ? sub.getConvertedByUser().getId() : null,
                sub.getConvertedByUser() != null ? sub.getConvertedByUser().getFullName() : null,
                sub.getConvertedAt(),
                sub.getCreatedAt(),
                sub.getUpdatedAt(),
                images,
                offers,
                decisions,
                statusHistory
        );
    }
}
