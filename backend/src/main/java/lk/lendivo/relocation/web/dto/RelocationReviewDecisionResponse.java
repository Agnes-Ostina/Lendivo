package lk.lendivo.relocation.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lk.lendivo.relocation.domain.RelocationDecisionType;
import lk.lendivo.relocation.domain.RelocationReviewDecision;

public record RelocationReviewDecisionResponse(
        UUID id,
        UUID shopId,
        String shopName,
        RelocationDecisionType decisionType,
        UUID decidedByUserId,
        String decidedByName,
        String reason,
        BigDecimal offerAmount,
        Instant decidedAt
) {
    public static RelocationReviewDecisionResponse from(RelocationReviewDecision decision) {
        return new RelocationReviewDecisionResponse(
                decision.getId(),
                decision.getShop().getId(),
                decision.getShop().getName(),
                decision.getDecisionType(),
                decision.getDecidedByUser().getId(),
                decision.getDecidedByUser().getFullName(),
                decision.getReason(),
                decision.getOfferAmount(),
                decision.getDecidedAt()
        );
    }
}
