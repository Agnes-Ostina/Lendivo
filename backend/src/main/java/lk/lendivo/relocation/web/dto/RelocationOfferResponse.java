package lk.lendivo.relocation.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lk.lendivo.relocation.domain.RelocationOffer;
import lk.lendivo.relocation.domain.RelocationOfferStatus;

public record RelocationOfferResponse(
        UUID id,
        UUID shopId,
        String shopName,
        UUID offeredByUserId,
        String offeredByName,
        BigDecimal offerAmount,
        String currency,
        String offerNotes,
        RelocationOfferStatus status,
        Instant expiresAt,
        UUID respondedByUserId,
        String respondedByName,
        String responseNote,
        Instant respondedAt,
        Instant createdAt
) {
    public static RelocationOfferResponse from(RelocationOffer offer) {
        return new RelocationOfferResponse(
                offer.getId(),
                offer.getShop().getId(),
                offer.getShop().getName(),
                offer.getOfferedByUser().getId(),
                offer.getOfferedByUser().getFullName(),
                offer.getOfferAmount(),
                offer.getCurrency(),
                offer.getOfferNotes(),
                offer.getStatus(),
                offer.getExpiresAt(),
                offer.getRespondedByUser() != null ? offer.getRespondedByUser().getId() : null,
                offer.getRespondedByUser() != null ? offer.getRespondedByUser().getFullName() : null,
                offer.getResponseNote(),
                offer.getRespondedAt(),
                offer.getCreatedAt()
        );
    }
}
