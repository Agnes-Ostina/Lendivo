package lk.lendivo.pricing.web.dto;

import java.time.Instant;

public record CalculateSettlementRequest(
        Instant actualReturnAt,
        Boolean finalizeSettlement
) {
}
