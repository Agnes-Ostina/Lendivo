package lk.lendivo.pricing.web;

import jakarta.validation.Valid;
import java.util.UUID;
import lk.lendivo.identity.security.AuthenticatedUserPrincipal;
import lk.lendivo.identity.security.RoleAuthorization;
import lk.lendivo.pricing.service.RentalSettlementService;
import lk.lendivo.pricing.web.dto.CalculateSettlementRequest;
import lk.lendivo.pricing.web.dto.RecordDamageDeductionRequest;
import lk.lendivo.pricing.web.dto.RentalSettlementResponse;
import lk.lendivo.pricing.web.dto.ReservationChargeBreakdownResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reservations/{reservationId}")
public class RentalSettlementController {

    private final RentalSettlementService settlementService;

    public RentalSettlementController(RentalSettlementService settlementService) {
        this.settlementService = settlementService;
    }

    @GetMapping("/charge-breakdown")
    public ResponseEntity<ReservationChargeBreakdownResponse> getChargeBreakdown(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID reservationId
    ) {
        return ResponseEntity.ok(settlementService.getChargeBreakdown(principal, reservationId));
    }

    @PostMapping("/settlement/calculate")
    @PreAuthorize(RoleAuthorization.HAS_ANY_PROVIDER_OR_ADMIN)
    public ResponseEntity<RentalSettlementResponse> calculateSettlement(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID reservationId,
            @Valid @RequestBody(required = false) CalculateSettlementRequest request
    ) {
        return ResponseEntity.ok(
                settlementService.calculateOrRecalculateSettlement(principal, reservationId, request));
    }

    @PostMapping("/settlement/damage-deductions")
    @PreAuthorize(RoleAuthorization.HAS_ANY_PROVIDER_OR_ADMIN)
    public ResponseEntity<RentalSettlementResponse> recordDamageDeduction(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID reservationId,
            @Valid @RequestBody RecordDamageDeductionRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(settlementService.recordDamageDeduction(principal, reservationId, request));
    }

    @GetMapping("/settlement")
    public ResponseEntity<RentalSettlementResponse> getSettlement(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID reservationId
    ) {
        return ResponseEntity.ok(settlementService.getSettlement(principal, reservationId));
    }
}
