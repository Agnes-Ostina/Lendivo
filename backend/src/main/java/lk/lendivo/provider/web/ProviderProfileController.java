package lk.lendivo.provider.web;

import jakarta.validation.Valid;
import lk.lendivo.identity.security.AuthenticatedUserPrincipal;
import lk.lendivo.identity.security.RoleAuthorization;
import lk.lendivo.provider.domain.ProviderType;
import lk.lendivo.provider.service.ProviderProfileService;
import lk.lendivo.provider.web.dto.CreateProviderProfileRequest;
import lk.lendivo.provider.web.dto.ProviderOnboardingStatusResponse;
import lk.lendivo.provider.web.dto.ProviderProfileResponse;
import lk.lendivo.provider.web.dto.UpdateProviderProfileRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/providers/profile")
@PreAuthorize(RoleAuthorization.HAS_PROVIDER_PROFILE_ROLE)
public class ProviderProfileController {

    private final ProviderProfileService providerProfileService;

    public ProviderProfileController(ProviderProfileService providerProfileService) {
        this.providerProfileService = providerProfileService;
    }

    @PostMapping
    public ResponseEntity<ProviderProfileResponse> createProfile(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @Valid @RequestBody CreateProviderProfileRequest request
    ) {
        ProviderProfileResponse created = providerProfileService.createProfile(principal, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping
    public ResponseEntity<ProviderProfileResponse> getProfile(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @RequestParam(name = "providerType", required = false) ProviderType providerType
    ) {
        return ResponseEntity.ok(providerProfileService.getProfile(principal, providerType));
    }

    @PutMapping
    public ResponseEntity<ProviderProfileResponse> updateProfile(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @RequestParam(name = "providerType", required = false) ProviderType providerType,
            @Valid @RequestBody UpdateProviderProfileRequest request
    ) {
        return ResponseEntity.ok(providerProfileService.updateProfile(principal, providerType, request));
    }

    @GetMapping("/status")
    public ResponseEntity<ProviderOnboardingStatusResponse> getStatus(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @RequestParam(name = "providerType", required = false) ProviderType providerType
    ) {
        return ResponseEntity.ok(providerProfileService.getStatus(principal, providerType));
    }
}
