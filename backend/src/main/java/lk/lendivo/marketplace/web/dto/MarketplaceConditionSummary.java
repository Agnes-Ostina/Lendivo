package lk.lendivo.marketplace.web.dto;

import lk.lendivo.catalogue.domain.RentalItemCondition;

public record MarketplaceConditionSummary(
        boolean hasConditionNotes,
        String preExistingDamage,
        String wearAndTear,
        String missingAccessories,
        String specialNotes
) {
    public static MarketplaceConditionSummary from(RentalItemCondition condition) {
        if (condition == null) {
            return new MarketplaceConditionSummary(false, null, null, null, null);
        }
        boolean hasNotes = hasText(condition.getPreExistingDamage())
                || hasText(condition.getWearAndTear())
                || hasText(condition.getMissingAccessories())
                || hasText(condition.getSpecialNotes());
        return new MarketplaceConditionSummary(
                hasNotes,
                condition.getPreExistingDamage(),
                condition.getWearAndTear(),
                condition.getMissingAccessories(),
                condition.getSpecialNotes()
        );
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
