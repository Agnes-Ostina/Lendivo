package lk.lendivo.shop.service;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import lk.lendivo.identity.domain.RoleCode;
import lk.lendivo.identity.domain.User;
import lk.lendivo.identity.repository.UserRepository;
import lk.lendivo.identity.security.AuthenticatedUserPrincipal;
import lk.lendivo.provider.domain.ProviderProfile;
import lk.lendivo.provider.domain.ProviderType;
import lk.lendivo.provider.domain.VerificationStatus;
import lk.lendivo.provider.exception.ProviderNotApprovedException;
import lk.lendivo.provider.repository.ProviderProfileRepository;
import lk.lendivo.shop.domain.Shop;
import lk.lendivo.shop.exception.DuplicateShopException;
import lk.lendivo.shop.exception.ShopAccessDeniedException;
import lk.lendivo.shop.exception.ShopNotFoundException;
import lk.lendivo.shop.exception.ShopValidationException;
import lk.lendivo.shop.repository.ShopRepository;
import lk.lendivo.shop.web.dto.CreateShopRequest;
import lk.lendivo.shop.web.dto.ShopResponse;
import lk.lendivo.shop.web.dto.UpdateShopRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ShopService {

    private final ShopRepository shopRepository;
    private final ProviderProfileRepository providerProfileRepository;
    private final UserRepository userRepository;

    public ShopService(
            ShopRepository shopRepository,
            ProviderProfileRepository providerProfileRepository,
            UserRepository userRepository
    ) {
        this.shopRepository = shopRepository;
        this.providerProfileRepository = providerProfileRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public ShopResponse createShop(AuthenticatedUserPrincipal principal, CreateShopRequest request) {
        ProviderProfile approvedProfile = requireApprovedActiveShopOwner(principal);

        if (request.providerProfileId() != null
                && !request.providerProfileId().equals(approvedProfile.getId())) {
            throw new ShopAccessDeniedException("You can only create shops for your own provider profile.");
        }

        String normalizedName = request.name().trim();
        if (shopRepository.existsActiveByProviderAndNormalizedName(
                approvedProfile.getId(),
                normalizedName.toLowerCase(Locale.ROOT),
                null
        )) {
            throw new DuplicateShopException();
        }

        Shop shop = new Shop(
                approvedProfile,
                normalizedName,
                normalizeOptional(request.description()),
                request.contactPhone().trim(),
                normalizeOptionalEmail(request.contactEmail()),
                normalizeOptional(request.rentalTerms())
        );

        try {
            Shop saved = shopRepository.saveAndFlush(shop);
            return ShopResponse.from(saved);
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateShopException();
        }
    }

    @Transactional(readOnly = true)
    public List<ShopResponse> listShops(AuthenticatedUserPrincipal principal) {
        if (isAdmin(principal)) {
            return shopRepository.findAllByOrderByCreatedAtDesc().stream()
                    .map(ShopResponse::from)
                    .toList();
        }

        requireActiveAccount(principal);
        return providerProfileRepository
                .findByUserIdAndProviderType(principal.userId(), ProviderType.SHOP_OWNER)
                .map(profile -> shopRepository.findAllByProviderProfileIdOrderByCreatedAtDesc(profile.getId())
                        .stream()
                        .map(ShopResponse::from)
                        .toList())
                .orElseGet(List::of);
    }

    @Transactional(readOnly = true)
    public ShopResponse getShop(AuthenticatedUserPrincipal principal, UUID shopId) {
        Shop shop = getAuthorizedShopForRead(principal, shopId);
        return ShopResponse.from(shop);
    }

    @Transactional
    public ShopResponse updateShop(
            AuthenticatedUserPrincipal principal,
            UUID shopId,
            UpdateShopRequest request
    ) {
        ProviderProfile approvedProfile = requireApprovedActiveShopOwner(principal);

        if (request.providerProfileId() != null
                && !request.providerProfileId().equals(approvedProfile.getId())) {
            throw new ShopAccessDeniedException("You cannot reassign a shop to another provider profile.");
        }

        Shop shop = getOwnedShopForMutation(principal, approvedProfile, shopId);
        if (!shop.isActive()) {
            throw new ShopValidationException(
                    "Inactive shops cannot be updated.",
                    Map.of("status", "Inactive shops cannot be updated.")
            );
        }

        String normalizedName = request.name().trim();
        if (shopRepository.existsActiveByProviderAndNormalizedName(
                approvedProfile.getId(),
                normalizedName.toLowerCase(Locale.ROOT),
                shop.getId()
        )) {
            throw new DuplicateShopException();
        }

        shop.updateDetails(
                normalizedName,
                normalizeOptional(request.description()),
                request.contactPhone().trim(),
                normalizeOptionalEmail(request.contactEmail()),
                normalizeOptional(request.rentalTerms())
        );

        try {
            Shop saved = shopRepository.saveAndFlush(shop);
            return ShopResponse.from(saved);
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateShopException();
        }
    }

    @Transactional
    public ShopResponse deactivateShop(AuthenticatedUserPrincipal principal, UUID shopId) {
        Shop shop;
        if (isAdmin(principal)) {
            requireActiveAccount(principal);
            shop = shopRepository.findWithOwnerById(shopId).orElseThrow(ShopNotFoundException::new);
        } else {
            ProviderProfile approvedProfile = requireApprovedActiveShopOwner(principal);
            shop = getOwnedShopForMutation(principal, approvedProfile, shopId);
        }

        if (shop.isActive()) {
            shop.deactivate();
            shop = shopRepository.saveAndFlush(shop);
        }
        return ShopResponse.from(shop);
    }

    ProviderProfile requireApprovedActiveShopOwner(AuthenticatedUserPrincipal principal) {
        requireActiveAccount(principal);

        if (!principal.roles().contains(RoleCode.SHOP_OWNER)) {
            throw new ShopAccessDeniedException("Only approved shop owners can manage rental shops.");
        }

        ProviderProfile profile = providerProfileRepository
                .findByUserIdAndProviderType(principal.userId(), ProviderType.SHOP_OWNER)
                .orElseThrow(() -> new ProviderNotApprovedException(
                        "Complete your Shop Owner provider profile and wait for administrator approval before managing shops."));

        if (profile.getVerificationStatus() != VerificationStatus.APPROVED) {
            throw new ProviderNotApprovedException(
                    "Your Shop Owner profile must be approved by an administrator before managing rental shops.");
        }
        return profile;
    }

    Shop getAuthorizedShopForRead(AuthenticatedUserPrincipal principal, UUID shopId) {
        requireActiveAccount(principal);
        Shop shop = shopRepository.findWithOwnerById(shopId).orElseThrow(ShopNotFoundException::new);

        if (isAdmin(principal)) {
            return shop;
        }
        if (!shop.getProviderProfile().getUser().getId().equals(principal.userId())) {
            throw new ShopAccessDeniedException("You do not have permission to access this shop.");
        }
        return shop;
    }

    Shop getOwnedShopForMutation(
            AuthenticatedUserPrincipal principal,
            ProviderProfile approvedProfile,
            UUID shopId
    ) {
        Shop shop = shopRepository.findWithOwnerById(shopId).orElseThrow(ShopNotFoundException::new);
        if (!shop.getProviderProfile().getId().equals(approvedProfile.getId())
                || !shop.getProviderProfile().getUser().getId().equals(principal.userId())) {
            throw new ShopAccessDeniedException("You do not have permission to modify this shop.");
        }
        return shop;
    }

    boolean isAdmin(AuthenticatedUserPrincipal principal) {
        return principal.roles().contains(RoleCode.ADMIN);
    }

    void requireActiveAccount(AuthenticatedUserPrincipal principal) {
        User user = userRepository.findWithRolesById(principal.userId())
                .orElseThrow(() -> new ShopAccessDeniedException("Account is not active."));
        if (!user.isActive()) {
            throw new ShopAccessDeniedException("Inactive accounts cannot manage rental shops.");
        }
    }

    private static String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String normalizeOptionalEmail(String value) {
        String normalized = normalizeOptional(value);
        return normalized == null ? null : normalized.toLowerCase(Locale.ROOT);
    }
}
