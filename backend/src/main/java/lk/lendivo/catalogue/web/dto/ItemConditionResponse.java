package lk.lendivo.catalogue.web.dto;

import java.time.Instant;
import java.util.UUID;
import lk.lendivo.catalogue.domain.ConditionRecordType;
import lk.lendivo.catalogue.domain.RentalItemCondition;

public record ItemConditionResponse(
        UUID id,
        ConditionRecordType recordType,
        String preExistingDamage,
        String wearAndTear,
        String missingAccessories,
        String specialNotes,
        Instant updatedAt
) {
    public static ItemConditionResponse from(RentalItemCondition condition) {
        return new ItemConditionResponse(
                condition.getId(),
                condition.getRecordType(),
                condition.getPreExistingDamage(),
                condition.getWearAndTear(),
                condition.getMissingAccessories(),
                condition.getSpecialNotes(),
                condition.getUpdatedAt()
        );
    }
}
