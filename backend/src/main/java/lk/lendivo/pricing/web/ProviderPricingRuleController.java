package lk.lendivo.pricing.web;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lk.lendivo.identity.security.AuthenticatedUserPrincipal;
import lk.lendivo.identity.security.RoleAuthorization;
import lk.lendivo.pricing.service.ProviderPricingRuleService;
import lk.lendivo.pricing.web.dto.ProviderPricingRuleResponse;
import lk.lendivo.pricing.web.dto.SavePricingRuleRequest;
import lk.lendivo.pricing.web.dto.TogglePricingRuleStatusRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/provider/pricing-rules")
public class ProviderPricingRuleController {

    private final ProviderPricingRuleService ruleService;

    public ProviderPricingRuleController(ProviderPricingRuleService ruleService) {
        this.ruleService = ruleService;
    }

    @PostMapping
    @PreAuthorize(RoleAuthorization.HAS_ANY_PROVIDER)
    public ResponseEntity<ProviderPricingRuleResponse> createRule(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @Valid @RequestBody SavePricingRuleRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ruleService.createRule(principal, request));
    }

    @GetMapping
    @PreAuthorize(RoleAuthorization.HAS_ANY_PROVIDER_OR_ADMIN)
    public ResponseEntity<List<ProviderPricingRuleResponse>> listRules(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal
    ) {
        return ResponseEntity.ok(ruleService.listRules(principal));
    }

    @GetMapping("/{ruleId}")
    @PreAuthorize(RoleAuthorization.HAS_ANY_PROVIDER_OR_ADMIN)
    public ResponseEntity<ProviderPricingRuleResponse> getRule(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID ruleId
    ) {
        return ResponseEntity.ok(ruleService.getRule(principal, ruleId));
    }

    @PutMapping("/{ruleId}")
    @PreAuthorize(RoleAuthorization.HAS_ANY_PROVIDER)
    public ResponseEntity<ProviderPricingRuleResponse> updateRule(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID ruleId,
            @Valid @RequestBody SavePricingRuleRequest request
    ) {
        return ResponseEntity.ok(ruleService.updateRule(principal, ruleId, request));
    }

    @PatchMapping("/{ruleId}/status")
    @PreAuthorize(RoleAuthorization.HAS_ANY_PROVIDER_OR_ADMIN)
    public ResponseEntity<ProviderPricingRuleResponse> toggleStatus(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID ruleId,
            @Valid @RequestBody TogglePricingRuleStatusRequest request
    ) {
        return ResponseEntity.ok(ruleService.toggleStatus(principal, ruleId, request.active()));
    }
}
