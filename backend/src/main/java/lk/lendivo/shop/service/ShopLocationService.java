package lk.lendivo.shop.service;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import lk.lendivo.identity.security.AuthenticatedUserPrincipal;
import lk.lendivo.provider.domain.ProviderProfile;
import lk.lendivo.shop.domain.Shop;
import lk.lendivo.shop.domain.ShopLocation;
import lk.lendivo.shop.exception.DuplicateShopLocationException;
import lk.lendivo.shop.exception.ShopLocationNotFoundException;
import lk.lendivo.shop.exception.ShopValidationException;
import lk.lendivo.shop.repository.ShopLocationRepository;
import lk.lendivo.shop.web.dto.CreateShopLocationRequest;
import lk.lendivo.shop.web.dto.ShopLocationResponse;
import lk.lendivo.shop.web.dto.UpdateShopLocationRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ShopLocationService {

    private final ShopLocationRepository shopLocationRepository;
    private final ShopService shopService;

    public ShopLocationService(ShopLocationRepository shopLocationRepository, ShopService shopService) {
        this.shopLocationRepository = shopLocationRepository;
        this.shopService = shopService;
    }

    @Transactional
    public ShopLocationResponse addLocation(
            AuthenticatedUserPrincipal principal,
            UUID shopId,
            CreateShopLocationRequest request
    ) {
        ProviderProfile approvedProfile = shopService.requireApprovedActiveShopOwner(principal);
        Shop shop = shopService.getOwnedShopForMutation(principal, approvedProfile, shopId);

        if (!shop.isActive()) {
            throw new ShopValidationException(
                    "Locations cannot be added to an inactive shop.",
                    Map.of("shop", "Locations cannot be added to an inactive shop.")
            );
        }

        validateLocationBusinessRules(request.latitude(), request.longitude(), request.operatingHours());

        String normalizedName = request.locationName().trim();
        if (shopLocationRepository.existsActiveByShopAndNormalizedName(
                shop.getId(),
                normalizedName.toLowerCase(Locale.ROOT),
                null
        )) {
            throw new DuplicateShopLocationException();
        }

        boolean shouldBePrimary = Boolean.TRUE.equals(request.primaryLocation())
                || shopLocationRepository.countActiveByShopId(shop.getId()) == 0;

        if (shouldBePrimary) {
            shopLocationRepository.clearPrimaryForShop(shop.getId(), null);
        }

        ShopLocation location = new ShopLocation(
                shop,
                normalizedName,
                request.addressLine().trim(),
                request.city().trim(),
                request.district().trim(),
                request.latitude(),
                request.longitude(),
                normalizeOptional(request.contactPhone()),
                request.operatingHours().trim(),
                shouldBePrimary
        );

        try {
            ShopLocation saved = shopLocationRepository.saveAndFlush(location);
            return ShopLocationResponse.from(saved);
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateShopLocationException();
        }
    }

    @Transactional(readOnly = true)
    public List<ShopLocationResponse> listLocations(AuthenticatedUserPrincipal principal, UUID shopId) {
        Shop shop = shopService.getAuthorizedShopForRead(principal, shopId);
        return shopLocationRepository.findAllByShopIdOrderByPrimaryLocationDescCreatedAtAsc(shop.getId())
                .stream()
                .map(ShopLocationResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public ShopLocationResponse getLocation(
            AuthenticatedUserPrincipal principal,
            UUID shopId,
            UUID locationId
    ) {
        Shop shop = shopService.getAuthorizedShopForRead(principal, shopId);
        ShopLocation location = shopLocationRepository.findByIdAndShopId(locationId, shop.getId())
                .orElseThrow(ShopLocationNotFoundException::new);
        return ShopLocationResponse.from(location);
    }

    @Transactional
    public ShopLocationResponse updateLocation(
            AuthenticatedUserPrincipal principal,
            UUID shopId,
            UUID locationId,
            UpdateShopLocationRequest request
    ) {
        ProviderProfile approvedProfile = shopService.requireApprovedActiveShopOwner(principal);
        Shop shop = shopService.getOwnedShopForMutation(principal, approvedProfile, shopId);

        if (!shop.isActive()) {
            throw new ShopValidationException(
                    "Locations belonging to an inactive shop cannot be updated.",
                    Map.of("shop", "Locations belonging to an inactive shop cannot be updated.")
            );
        }

        ShopLocation location = shopLocationRepository.findByIdAndShopId(locationId, shop.getId())
                .orElseThrow(ShopLocationNotFoundException::new);

        if (!location.isActive()) {
            throw new ShopValidationException(
                    "Inactive locations cannot be updated.",
                    Map.of("status", "Inactive locations cannot be updated.")
            );
        }

        validateLocationBusinessRules(request.latitude(), request.longitude(), request.operatingHours());

        String normalizedName = request.locationName().trim();
        if (shopLocationRepository.existsActiveByShopAndNormalizedName(
                shop.getId(),
                normalizedName.toLowerCase(Locale.ROOT),
                location.getId()
        )) {
            throw new DuplicateShopLocationException();
        }

        boolean newPrimary = request.primaryLocation() != null
                ? request.primaryLocation()
                : location.isPrimaryLocation();

        if (newPrimary && !location.isPrimaryLocation()) {
            shopLocationRepository.clearPrimaryForShop(shop.getId(), location.getId());
        }

        location.updateDetails(
                normalizedName,
                request.addressLine().trim(),
                request.city().trim(),
                request.district().trim(),
                request.latitude(),
                request.longitude(),
                normalizeOptional(request.contactPhone()),
                request.operatingHours().trim(),
                newPrimary
        );

        try {
            ShopLocation saved = shopLocationRepository.saveAndFlush(location);
            return ShopLocationResponse.from(saved);
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateShopLocationException();
        }
    }

    @Transactional
    public ShopLocationResponse deactivateLocation(
            AuthenticatedUserPrincipal principal,
            UUID shopId,
            UUID locationId
    ) {
        Shop shop;
        if (shopService.isAdmin(principal)) {
            shop = shopService.getAuthorizedShopForRead(principal, shopId);
        } else {
            ProviderProfile approvedProfile = shopService.requireApprovedActiveShopOwner(principal);
            shop = shopService.getOwnedShopForMutation(principal, approvedProfile, shopId);
        }

        ShopLocation location = shopLocationRepository.findByIdAndShopId(locationId, shop.getId())
                .orElseThrow(ShopLocationNotFoundException::new);

        if (location.isActive()) {
            location.deactivate();
            location = shopLocationRepository.saveAndFlush(location);
        }
        return ShopLocationResponse.from(location);
    }

    private void validateLocationBusinessRules(
            BigDecimal latitude,
            BigDecimal longitude,
            String operatingHours
    ) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();

        if ((latitude == null) != (longitude == null)) {
            String message = "Both latitude and longitude must be provided together.";
            if (latitude == null) {
                fieldErrors.put("latitude", message);
            } else {
                fieldErrors.put("longitude", message);
            }
        }

        if (!OperatingHoursValidator.isValid(operatingHours)) {
            fieldErrors.put(
                    "operatingHours",
                    "Enter valid operating hours (for example: Mon-Sat 08:30-18:00, Daily 9:00 AM - 6:00 PM, or 24/7)."
            );
        }

        if (!fieldErrors.isEmpty()) {
            throw new ShopValidationException("Validation failed.", fieldErrors);
        }
    }

    private static String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
