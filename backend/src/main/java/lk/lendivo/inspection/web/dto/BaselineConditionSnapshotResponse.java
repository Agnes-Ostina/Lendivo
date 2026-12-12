package lk.lendivo.inspection.web.dto;

import java.util.List;
import java.util.UUID;

public record BaselineConditionSnapshotResponse(
        String preExistingDamage,
        String wearAndTear,
        String missingAccessories,
        String specialNotes,
        List<BaselinePhoto> photos
) {
    public record BaselinePhoto(
            UUID id,
            String originalFilename,
            String accessUrl
    ) {
    }
}
