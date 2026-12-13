package lk.lendivo.payment.service;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import lk.lendivo.identity.domain.RoleCode;
import lk.lendivo.identity.domain.User;
import lk.lendivo.identity.repository.UserRepository;
import lk.lendivo.identity.security.AuthenticatedUserPrincipal;
import lk.lendivo.payment.domain.ProviderPaymentSettings;
import lk.lendivo.payment.exception.PaymentAccessDeniedException;
import lk.lendivo.payment.exception.PaymentValidationException;
import lk.lendivo.payment.repository.ProviderPaymentSettingsRepository;
import lk.lendivo.payment.web.dto.ProviderPaymentSettingsResponse;
import lk.lendivo.payment.web.dto.UpdateProviderPaymentSettingsRequest;
import lk.lendivo.provider.domain.ProviderProfile;
import lk.lendivo.provider.exception.ProviderProfileNotFoundException;
import lk.lendivo.provider.repository.ProviderProfileRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProviderPaymentSettingsService {

    private final ProviderPaymentSettingsRepository settingsRepository;
    private final ProviderProfileRepository providerProfileRepository;
    private final UserRepository userRepository;

    public ProviderPaymentSettingsService(
            ProviderPaymentSettingsRepository settingsRepository,
            ProviderProfileRepository providerProfileRepository,
            UserRepository userRepository
    ) {
        this.settingsRepository = settingsRepository;
        this.providerProfileRepository = providerProfileRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public ProviderPaymentSettingsResponse getSettings(
            AuthenticatedUserPrincipal principal,
            UUID requestedProfileId
    ) {
        requireActiveUser(principal.userId());
        ProviderProfile profile = resolveAuthorizedProfile(principal, requestedProfileId);
        return settingsRepository.findByProviderProfileId(profile.getId())
                .map(ProviderPaymentSettingsResponse::from)
                .orElseGet(() -> ProviderPaymentSettingsResponse.defaultFor(profile));
    }

    @Transactional
    public ProviderPaymentSettingsResponse updateSettings(
            AuthenticatedUserPrincipal principal,
            UpdateProviderPaymentSettingsRequest request
    ) {
        User actor = requireActiveUser(principal.userId());
        boolean onlineEnabled = Boolean.TRUE.equals(request.onlinePaymentEnabled());
        boolean payAtShopEnabled = Boolean.TRUE.equals(request.payAtShopEnabled());

        if (!onlineEnabled && !payAtShopEnabled) {
            throw new PaymentValidationException(
                    "At least one payment method must remain enabled.",
                    Map.of("paymentMethods", "Enable either online payment (PayHere) or pay-at-shop.")
            );
        }

        ProviderProfile profile = resolveAuthorizedProfile(principal, request.providerProfileId());
        ProviderPaymentSettings settings = settingsRepository.findByProviderProfileId(profile.getId())
                .map(existing -> {
                    existing.updateSettings(onlineEnabled, payAtShopEnabled, actor);
                    return existing;
                })
                .orElseGet(() -> new ProviderPaymentSettings(
                        profile,
                        onlineEnabled,
                        payAtShopEnabled,
                        actor
                ));

        ProviderPaymentSettings saved = settingsRepository.saveAndFlush(settings);
        return ProviderPaymentSettingsResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public EffectivePaymentMethods getEffectiveMethodsForProfile(UUID providerProfileId) {
        return settingsRepository.findByProviderProfileId(providerProfileId)
                .map(s -> new EffectivePaymentMethods(s.isOnlinePaymentEnabled(), s.isPayAtShopEnabled()))
                .orElse(new EffectivePaymentMethods(true, false));
    }

    private ProviderProfile resolveAuthorizedProfile(
            AuthenticatedUserPrincipal principal,
            UUID requestedProfileId
    ) {
        boolean isAdmin = principal.roles().contains(RoleCode.ADMIN);
        if (requestedProfileId != null) {
            ProviderProfile profile = providerProfileRepository.findById(requestedProfileId)
                    .orElseThrow(ProviderProfileNotFoundException::new);
            if (!isAdmin && !profile.getUser().getId().equals(principal.userId())) {
                throw new PaymentAccessDeniedException(
                        "You do not have permission to manage payment settings for another provider.");
            }
            if (!profile.getProviderType().isRentalListingCapable()) {
                throw new PaymentAccessDeniedException(
                        "Payment settings are only applicable to rental providers (Shop Owners and Individual Lenders).");
            }
            return profile;
        }

        List<ProviderProfile> profiles = providerProfileRepository
                .findAllByUserIdOrderByCreatedAtAsc(principal.userId())
                .stream()
                .filter(p -> p.getProviderType().isRentalListingCapable())
                .toList();

        if (profiles.isEmpty()) {
            throw new ProviderProfileNotFoundException();
        }
        return profiles.get(0);
    }

    private User requireActiveUser(UUID userId) {
        User user = userRepository.findWithRolesById(userId)
                .orElseThrow(() -> new PaymentAccessDeniedException("Account is not active."));
        if (!user.isActive()) {
            throw new PaymentAccessDeniedException("Inactive accounts cannot manage payment settings.");
        }
        return user;
    }

    public record EffectivePaymentMethods(boolean onlinePaymentEnabled, boolean payAtShopEnabled) {
    }
}
