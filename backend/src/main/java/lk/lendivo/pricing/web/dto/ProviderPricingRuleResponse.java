package lk.lendivo.pricing.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lk.lendivo.catalogue.domain.RentalRateUnit;
import lk.lendivo.pricing.domain.AdvancePaymentType;
import lk.lendivo.pricing.domain.LateFeeUnit;
import lk.lendivo.pricing.domain.ProviderPricingRule;

public record ProviderPricingRuleResponse(
        UUID id,
        UUID providerProfileId,
        String providerDisplayName,
        UUID shopId,
        String shopName,
        String ruleName,
        BigDecimal rentalRate,
        RentalRateUnit rentalRateUnit,
        int minRentalDuration,
        AdvancePaymentType advancePaymentType,
        BigDecimal advancePaymentValue,
        BigDecimal refundableDeposit,
        BigDecimal lateFeeAmount,
        LateFeeUnit lateFeeUnit,
        String additionalChargeDescription,
        BigDecimal additionalChargeAmount,
        boolean active,
        LocalDate effectiveFrom,
        LocalDate effectiveTo,
        Instant createdAt,
        Instant updatedAt
) {
    public static ProviderPricingRuleResponse from(ProviderPricingRule rule) {
        return new ProviderPricingRuleResponse(
                rule.getId(),
                rule.getProviderProfile().getId(),
                rule.getProviderProfile().getDisplayName(),
                rule.getShop() != null ? rule.getShop().getId() : null,
                rule.getShop() != null ? rule.getShop().getName() : null,
                rule.getRuleName(),
                rule.getRentalRate(),
                rule.getRentalRateUnit(),
                rule.getMinRentalDuration(),
                rule.getAdvancePaymentType(),
                rule.getAdvancePaymentValue(),
                rule.getRefundableDeposit(),
                rule.getLateFeeAmount(),
                rule.getLateFeeUnit(),
                rule.getAdditionalChargeDescription(),
                rule.getAdditionalChargeAmount(),
                rule.isActive(),
                rule.getEffectiveFrom(),
                rule.getEffectiveTo(),
                rule.getCreatedAt(),
                rule.getUpdatedAt()
        );
    }
}
