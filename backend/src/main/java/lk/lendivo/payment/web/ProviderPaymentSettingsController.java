package lk.lendivo.payment.web;

import jakarta.validation.Valid;
import java.util.UUID;
import lk.lendivo.identity.security.AuthenticatedUserPrincipal;
import lk.lendivo.payment.service.ProviderPaymentSettingsService;
import lk.lendivo.payment.web.dto.ProviderPaymentSettingsResponse;
import lk.lendivo.payment.web.dto.UpdateProviderPaymentSettingsRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/provider/payment-settings")
@PreAuthorize("hasAnyRole('SHOP_OWNER','INDIVIDUAL_LENDER','ADMIN')")
public class ProviderPaymentSettingsController {

    private final ProviderPaymentSettingsService settingsService;

    public ProviderPaymentSettingsController(ProviderPaymentSettingsService settingsService) {
        this.settingsService = settingsService;
    }

    @GetMapping
    public ProviderPaymentSettingsResponse getSettings(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @RequestParam(required = false) UUID providerProfileId
    ) {
        return settingsService.getSettings(principal, providerProfileId);
    }

    @PutMapping
    public ProviderPaymentSettingsResponse updateSettings(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @Valid @RequestBody UpdateProviderPaymentSettingsRequest request
    ) {
        return settingsService.updateSettings(principal, request);
    }
}
