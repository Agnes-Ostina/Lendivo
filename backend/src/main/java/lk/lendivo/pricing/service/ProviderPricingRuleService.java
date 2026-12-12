package lk.lendivo.pricing.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lk.lendivo.identity.domain.RoleCode;
import lk.lendivo.identity.domain.User;
import lk.lendivo.identity.repository.UserRepository;
import lk.lendivo.identity.security.AuthenticatedUserPrincipal;
import lk.lendivo.pricing.domain.AdvancePaymentType;
import lk.lendivo.pricing.domain.ProviderPricingRule;
import lk.lendivo.pricing.exception.PricingAccessDeniedException;
import lk.lendivo.pricing.exception.PricingRuleNotFoundException;
import lk.lendivo.pricing.exception.PricingValidationException;
import lk.lendivo.pricing.repository.ProviderPricingRuleRepository;
import lk.lendivo.pricing.web.dto.ProviderPricingRuleResponse;
import lk.lendivo.pricing.web.dto.SavePricingRuleRequest;
import lk.lendivo.provider.domain.ProviderProfile;
import lk.lendivo.provider.domain.ProviderType;
import lk.lendivo.provider.repository.ProviderProfileRepository;
import lk.lendivo.shop.domain.Shop;
import lk.lendivo.shop.exception.ShopNotFoundException;
import lk.lendivo.shop.repository.ShopRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProviderPricingRuleService {

    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final ProviderPricingRuleRepository ruleRepository;
    private final ProviderProfileRepository providerProfileRepository;
    private final ShopRepository shopRepository;
    private final UserRepository userRepository;

    public ProviderPricingRuleService(
            ProviderPricingRuleRepository ruleRepository,
            ProviderProfileRepository providerProfileRepository,
            ShopRepository shopRepository,
            UserRepository userRepository
    ) {
        this.ruleRepository = ruleRepository;
        this.providerProfileRepository = providerProfileRepository;
        this.shopRepository = shopRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public ProviderPricingRuleResponse createRule(
            AuthenticatedUserPrincipal principal,
            SavePricingRuleRequest request
    ) {
        requireActiveUser(principal.userId());
        validateBusinessRules(request);

        Shop shop = null;
        ProviderProfile providerProfile;
        if (request.shopId() != null) {
            shop = shopRepository.findWithOwnerById(request.shopId())
                    .orElseThrow(ShopNotFoundException::new);
            if (!shop.getProviderProfile().getUser().getId().equals(principal.userId())) {
                throw new PricingAccessDeniedException(
                        "You can only configure pricing rules for your own rental shops.");
            }
            providerProfile = shop.getProviderProfile();
        } else {
            providerProfile = resolveProviderProfile(principal);
        }

        ProviderPricingRule rule = new ProviderPricingRule(
                providerProfile,
                shop,
                request.ruleName().trim(),
                request.rentalRate(),
                request.rentalRateUnit(),
                request.minRentalDuration(),
                request.advancePaymentType(),
                request.advancePaymentValue(),
                request.refundableDeposit(),
                request.lateFeeAmount(),
                request.lateFeeUnit(),
                normalizeOptional(request.additionalChargeDescription()),
                request.additionalChargeAmount(),
                request.effectiveFrom(),
                request.effectiveTo()
        );

        return ProviderPricingRuleResponse.from(ruleRepository.saveAndFlush(rule));
    }

    @Transactional(readOnly = true)
    public List<ProviderPricingRuleResponse> listRules(AuthenticatedUserPrincipal principal) {
        requireActiveUser(principal.userId());
        List<ProviderPricingRule> rules = isAdmin(principal)
                ? ruleRepository.findAllByOrderByCreatedAtDesc()
                : ruleRepository.findAllByProviderProfileUserIdOrderByCreatedAtDesc(principal.userId());
        return rules.stream().map(ProviderPricingRuleResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public ProviderPricingRuleResponse getRule(AuthenticatedUserPrincipal principal, UUID ruleId) {
        requireActiveUser(principal.userId());
        ProviderPricingRule rule = ruleRepository.findWithDetailsById(ruleId)
                .orElseThrow(PricingRuleNotFoundException::new);
        if (!isAdmin(principal)
                && !rule.getProviderProfile().getUser().getId().equals(principal.userId())) {
            throw new PricingAccessDeniedException("You do not have permission to view this pricing rule.");
        }
        return ProviderPricingRuleResponse.from(rule);
    }

    @Transactional
    public ProviderPricingRuleResponse updateRule(
            AuthenticatedUserPrincipal principal,
            UUID ruleId,
            SavePricingRuleRequest request
    ) {
        requireActiveUser(principal.userId());
        validateBusinessRules(request);

        ProviderPricingRule rule = ruleRepository.findWithDetailsById(ruleId)
                .orElseThrow(PricingRuleNotFoundException::new);
        if (!rule.getProviderProfile().getUser().getId().equals(principal.userId())) {
            throw new PricingAccessDeniedException(
                    "You do not have permission to modify another provider's pricing rule.");
        }

        Shop shop = null;
        if (request.shopId() != null) {
            shop = shopRepository.findWithOwnerById(request.shopId())
                    .orElseThrow(ShopNotFoundException::new);
            if (!shop.getProviderProfile().getUser().getId().equals(principal.userId())) {
                throw new PricingAccessDeniedException(
                        "You can only assign pricing rules to your own rental shops.");
            }
        }

        rule.updateDetails(
                shop,
                request.ruleName().trim(),
                request.rentalRate(),
                request.rentalRateUnit(),
                request.minRentalDuration(),
                request.advancePaymentType(),
                request.advancePaymentValue(),
                request.refundableDeposit(),
                request.lateFeeAmount(),
                request.lateFeeUnit(),
                normalizeOptional(request.additionalChargeDescription()),
                request.additionalChargeAmount(),
                request.effectiveFrom(),
                request.effectiveTo()
        );

        return ProviderPricingRuleResponse.from(ruleRepository.saveAndFlush(rule));
    }

    @Transactional
    public ProviderPricingRuleResponse toggleStatus(
            AuthenticatedUserPrincipal principal,
            UUID ruleId,
            boolean active
    ) {
        requireActiveUser(principal.userId());
        ProviderPricingRule rule = ruleRepository.findWithDetailsById(ruleId)
                .orElseThrow(PricingRuleNotFoundException::new);
        if (!isAdmin(principal)
                && !rule.getProviderProfile().getUser().getId().equals(principal.userId())) {
            throw new PricingAccessDeniedException(
                    "You do not have permission to update this pricing rule status.");
        }
        rule.setActive(active);
        return ProviderPricingRuleResponse.from(ruleRepository.saveAndFlush(rule));
    }

    /**
     * Resolves the most specific active pricing rule effective on {@code date}:
     * shop-specific rule takes precedence over provider-level default rule.
     */
    @Transactional(readOnly = true)
    public Optional<ProviderPricingRule> findApplicableRule(
            ProviderProfile providerProfile,
            Shop shop,
            LocalDate date
    ) {
        if (shop != null) {
            Optional<ProviderPricingRule> shopRule = ruleRepository
                    .findAllByShopIdAndActiveTrueOrderByUpdatedAtDesc(shop.getId())
                    .stream()
                    .filter(rule -> rule.isEffectiveOn(date))
                    .findFirst();
            if (shopRule.isPresent()) {
                return shopRule;
            }
        }
        if (providerProfile != null) {
            return ruleRepository
                    .findAllByProviderProfileIdAndActiveTrueOrderByUpdatedAtDesc(providerProfile.getId())
                    .stream()
                    .filter(rule -> rule.getShop() == null && rule.isEffectiveOn(date))
                    .findFirst();
        }
        return Optional.empty();
    }

    private void validateBusinessRules(SavePricingRuleRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();

        if (request.advancePaymentType() == AdvancePaymentType.PERCENTAGE
                && request.advancePaymentValue().compareTo(HUNDRED) > 0) {
            errors.put("advancePaymentValue", "Advance payment percentage must be between 0 and 100.");
        }

        if (request.additionalChargeAmount().compareTo(BigDecimal.ZERO) > 0
                && (request.additionalChargeDescription() == null
                || request.additionalChargeDescription().isBlank())) {
            errors.put(
                    "additionalChargeDescription",
                    "Provide a description when an additional charge amount is configured."
            );
        }

        if (request.effectiveFrom() != null
                && request.effectiveTo() != null
                && request.effectiveTo().isBefore(request.effectiveFrom())) {
            errors.put("effectiveTo", "Effective end date must be on or after the effective start date.");
        }

        if (!errors.isEmpty()) {
            throw new PricingValidationException("Invalid pricing rule configuration.", errors);
        }
    }

    private ProviderProfile resolveProviderProfile(AuthenticatedUserPrincipal principal) {
        if (principal.roles().contains(RoleCode.SHOP_OWNER)) {
            Optional<ProviderProfile> shopOwner = providerProfileRepository
                    .findByUserIdAndProviderType(principal.userId(), ProviderType.SHOP_OWNER);
            if (shopOwner.isPresent()) {
                return shopOwner.get();
            }
        }
        if (principal.roles().contains(RoleCode.INDIVIDUAL_LENDER)) {
            Optional<ProviderProfile> lender = providerProfileRepository
                    .findByUserIdAndProviderType(principal.userId(), ProviderType.INDIVIDUAL_LENDER);
            if (lender.isPresent()) {
                return lender.get();
            }
        }
        throw new PricingValidationException(
                "Complete your provider profile before configuring pricing rules.",
                Map.of("providerProfile", "A Shop Owner or Individual Lender profile is required.")
        );
    }

    private void requireActiveUser(UUID userId) {
        User user = userRepository.findWithRolesById(userId)
                .orElseThrow(() -> new PricingAccessDeniedException("Account is not active."));
        if (!user.isActive()) {
            throw new PricingAccessDeniedException("Inactive accounts cannot manage pricing rules.");
        }
    }

    private static boolean isAdmin(AuthenticatedUserPrincipal principal) {
        return principal.roles().contains(RoleCode.ADMIN);
    }

    private static String normalizeOptional(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
