package lk.lendivo.catalogue.service;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import lk.lendivo.catalogue.domain.ConditionRecordType;
import lk.lendivo.catalogue.domain.ItemCategory;
import lk.lendivo.catalogue.domain.ListingStatus;
import lk.lendivo.catalogue.domain.RentalItem;
import lk.lendivo.catalogue.domain.RentalItemCondition;
import lk.lendivo.catalogue.domain.RentalItemOwnerType;
import lk.lendivo.catalogue.exception.ItemCategoryNotFoundException;
import lk.lendivo.catalogue.exception.RentalItemAccessDeniedException;
import lk.lendivo.catalogue.exception.RentalItemNotFoundException;
import lk.lendivo.catalogue.exception.RentalItemValidationException;
import lk.lendivo.catalogue.repository.ItemCategoryRepository;
import lk.lendivo.catalogue.repository.RentalItemConditionRepository;
import lk.lendivo.catalogue.repository.RentalItemImageRepository;
import lk.lendivo.catalogue.repository.RentalItemRepository;
import lk.lendivo.catalogue.web.dto.CreateRentalItemRequest;
import lk.lendivo.catalogue.web.dto.ItemConditionRequest;
import lk.lendivo.catalogue.web.dto.ItemConditionResponse;
import lk.lendivo.catalogue.web.dto.RentalItemImageResponse;
import lk.lendivo.catalogue.web.dto.RentalItemResponse;
import lk.lendivo.catalogue.web.dto.UpdateRentalItemRequest;
import lk.lendivo.identity.domain.RoleCode;
import lk.lendivo.identity.domain.User;
import lk.lendivo.identity.repository.UserRepository;
import lk.lendivo.identity.security.AuthenticatedUserPrincipal;
import lk.lendivo.provider.domain.ProviderProfile;
import lk.lendivo.provider.domain.ProviderType;
import lk.lendivo.provider.exception.ProviderNotApprovedException;
import lk.lendivo.provider.repository.ProviderProfileRepository;
import lk.lendivo.provider.service.ProviderEligibilityService;
import lk.lendivo.shop.domain.Shop;
import lk.lendivo.shop.domain.ShopLocation;
import lk.lendivo.shop.exception.ShopLocationNotFoundException;
import lk.lendivo.shop.exception.ShopNotFoundException;
import lk.lendivo.shop.repository.ShopLocationRepository;
import lk.lendivo.shop.repository.ShopRepository;
import lk.lendivo.storage.ObjectStorageService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RentalItemService {

    private final RentalItemRepository rentalItemRepository;
    private final ItemCategoryRepository itemCategoryRepository;
    private final RentalItemConditionRepository conditionRepository;
    private final RentalItemImageRepository imageRepository;
    private final ShopRepository shopRepository;
    private final ShopLocationRepository shopLocationRepository;
    private final ProviderProfileRepository providerProfileRepository;
    private final ProviderEligibilityService providerEligibilityService;
    private final UserRepository userRepository;
    private final ObjectStorageService objectStorageService;

    public RentalItemService(
            RentalItemRepository rentalItemRepository,
            ItemCategoryRepository itemCategoryRepository,
            RentalItemConditionRepository conditionRepository,
            RentalItemImageRepository imageRepository,
            ShopRepository shopRepository,
            ShopLocationRepository shopLocationRepository,
            ProviderProfileRepository providerProfileRepository,
            ProviderEligibilityService providerEligibilityService,
            UserRepository userRepository,
            ObjectStorageService objectStorageService
    ) {
        this.rentalItemRepository = rentalItemRepository;
        this.itemCategoryRepository = itemCategoryRepository;
        this.conditionRepository = conditionRepository;
        this.imageRepository = imageRepository;
        this.shopRepository = shopRepository;
        this.shopLocationRepository = shopLocationRepository;
        this.providerProfileRepository = providerProfileRepository;
        this.providerEligibilityService = providerEligibilityService;
        this.userRepository = userRepository;
        this.objectStorageService = objectStorageService;
    }

    @Transactional
    public RentalItemResponse createItem(
            AuthenticatedUserPrincipal principal,
            CreateRentalItemRequest request
    ) {
        requireActiveAccount(principal);

        ItemCategory category = itemCategoryRepository.findByIdAndActiveTrue(request.categoryId())
                .orElseThrow(ItemCategoryNotFoundException::new);

        RentalItem item;
        if (request.ownerType() == RentalItemOwnerType.SHOP) {
            item = createShopOwnedItem(principal, request, category);
        } else {
            item = createLenderOwnedItem(principal, request, category);
        }

        RentalItem savedItem = rentalItemRepository.saveAndFlush(item);

        RentalItemCondition savedCondition = null;
        if (request.condition() != null) {
            savedCondition = upsertBaselineCondition(savedItem, request.condition());
        }

        return RentalItemResponse.from(savedItem, savedCondition, List.of());
    }

    @Transactional(readOnly = true)
    public List<RentalItemResponse> listItems(AuthenticatedUserPrincipal principal) {
        requireActiveAccount(principal);
        List<RentalItem> items = isAdmin(principal)
                ? rentalItemRepository.findAllByOrderByCreatedAtDesc()
                : rentalItemRepository.findAllOwnedByUserId(principal.userId());

        return items.stream()
                .map(this::toDetailedResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public RentalItemResponse getItem(AuthenticatedUserPrincipal principal, UUID itemId) {
        RentalItem item = getAuthorizedItemForRead(principal, itemId);
        return toDetailedResponse(item);
    }

    @Transactional
    public RentalItemResponse updateItem(
            AuthenticatedUserPrincipal principal,
            UUID itemId,
            UpdateRentalItemRequest request
    ) {
        RentalItem item = getOwnedItemForMutation(principal, itemId);

        ItemCategory category = itemCategoryRepository.findByIdAndActiveTrue(request.categoryId())
                .orElseThrow(ItemCategoryNotFoundException::new);

        ShopLocation location = null;
        if (item.getOwnerType() == RentalItemOwnerType.SHOP) {
            if (!item.getShop().isActive()) {
                throw new RentalItemValidationException(
                        "Cannot update items belonging to an inactive shop.",
                        Map.of("shopId", "Cannot update items belonging to an inactive shop.")
                );
            }
            if (request.shopLocationId() != null) {
                location = resolveActiveShopLocation(item.getShop(), request.shopLocationId());
            }
        } else if (request.shopLocationId() != null) {
            throw new RentalItemValidationException(
                    "Individual lender items cannot reference a shop location.",
                    Map.of("shopLocationId", "Shop location is not valid for individual lender items.")
            );
        }

        item.updateDetails(
                category,
                location,
                request.name().trim(),
                request.description().trim(),
                request.rentalRate(),
                request.rentalRateUnit(),
                request.refundableDeposit(),
                request.totalQuantity()
        );

        RentalItem savedItem = rentalItemRepository.saveAndFlush(item);

        if (request.condition() != null) {
            upsertBaselineCondition(savedItem, request.condition());
        }

        return toDetailedResponse(savedItem);
    }

    @Transactional
    public ItemConditionResponse updateCondition(
            AuthenticatedUserPrincipal principal,
            UUID itemId,
            ItemConditionRequest request
    ) {
        RentalItem item = getOwnedItemForMutation(principal, itemId);
        RentalItemCondition saved = upsertBaselineCondition(item, request);
        return ItemConditionResponse.from(saved);
    }

    @Transactional
    public RentalItemResponse publishItem(AuthenticatedUserPrincipal principal, UUID itemId) {
        RentalItem item = getOwnedItemForMutation(principal, itemId);

        if (item.getListingStatus() == ListingStatus.DEACTIVATED) {
            throw new RentalItemValidationException(
                    "This listing was deactivated by an administrator and cannot be published until reactivated.",
                    Map.of("listingStatus", "Contact an administrator to reactivate a moderated listing.")
            );
        }

        if (item.getOwnerType() == RentalItemOwnerType.SHOP) {
            providerEligibilityService.assertCanPublishListings(principal.userId(), ProviderType.SHOP_OWNER);
            if (!item.getShop().isActive()) {
                throw new RentalItemValidationException(
                        "Cannot publish an item belonging to an inactive shop.",
                        Map.of("shopId", "The shop must be active before publishing items.")
                );
            }
        } else {
            providerEligibilityService.assertCanPublishListings(principal.userId(), ProviderType.INDIVIDUAL_LENDER);
        }

        if (!item.getCategory().isActive()) {
            throw new RentalItemValidationException(
                    "Cannot publish an item with an inactive category.",
                    Map.of("categoryId", "Choose an active category before publishing.")
            );
        }

        item.publish();
        RentalItem saved = rentalItemRepository.saveAndFlush(item);
        return toDetailedResponse(saved);
    }

    @Transactional
    public RentalItemResponse unpublishItem(AuthenticatedUserPrincipal principal, UUID itemId) {
        RentalItem item = isAdmin(principal)
                ? getAuthorizedItemForRead(principal, itemId)
                : getOwnedItemForMutation(principal, itemId);

        if (item.getListingStatus() == ListingStatus.DEACTIVATED && !isAdmin(principal)) {
            throw new RentalItemValidationException(
                    "This listing was deactivated by an administrator and cannot be modified by a provider.",
                    Map.of("listingStatus", "Contact an administrator to reactivate a moderated listing.")
            );
        }

        item.unpublish();
        RentalItem saved = rentalItemRepository.saveAndFlush(item);
        return toDetailedResponse(saved);
    }

    RentalItem getAuthorizedItemForRead(AuthenticatedUserPrincipal principal, UUID itemId) {
        requireActiveAccount(principal);
        RentalItem item = rentalItemRepository.findWithDetailsById(itemId)
                .orElseThrow(RentalItemNotFoundException::new);

        if (isAdmin(principal)) {
            return item;
        }
        if (!item.resolveOwnerUserId().equals(principal.userId())) {
            throw new RentalItemAccessDeniedException("You do not have permission to access this rental item.");
        }
        return item;
    }

    RentalItem getOwnedItemForMutation(AuthenticatedUserPrincipal principal, UUID itemId) {
        requireActiveAccount(principal);
        RentalItem item = rentalItemRepository.findWithDetailsById(itemId)
                .orElseThrow(RentalItemNotFoundException::new);

        if (!item.resolveOwnerUserId().equals(principal.userId())) {
            throw new RentalItemAccessDeniedException("You do not have permission to modify this rental item.");
        }
        return item;
    }

    boolean isAdmin(AuthenticatedUserPrincipal principal) {
        return principal.roles().contains(RoleCode.ADMIN);
    }

    private RentalItem createShopOwnedItem(
            AuthenticatedUserPrincipal principal,
            CreateRentalItemRequest request,
            ItemCategory category
    ) {
        if (!principal.roles().contains(RoleCode.SHOP_OWNER)) {
            throw new RentalItemAccessDeniedException("Only Shop Owners can create shop rental items.");
        }
        if (request.shopId() == null) {
            throw new RentalItemValidationException(
                    "A shop must be selected for shop-owned rental items.",
                    Map.of("shopId", "Shop is required for shop-owned items.")
            );
        }
        if (request.providerProfileId() != null) {
            throw new RentalItemValidationException(
                    "Do not specify providerProfileId for shop-owned items.",
                    Map.of("providerProfileId", "Shop-owned items are linked via shopId.")
            );
        }

        Shop shop = shopRepository.findWithOwnerById(request.shopId())
                .orElseThrow(ShopNotFoundException::new);

        if (!shop.getProviderProfile().getUser().getId().equals(principal.userId())) {
            throw new RentalItemAccessDeniedException("You can only add items to your own rental shop.");
        }
        if (!shop.isActive()) {
            throw new RentalItemValidationException(
                    "Cannot create items for an inactive shop.",
                    Map.of("shopId", "Selected shop is inactive.")
            );
        }

        ShopLocation shopLocation = null;
        if (request.shopLocationId() != null) {
            shopLocation = resolveActiveShopLocation(shop, request.shopLocationId());
        }

        return RentalItem.forShop(
                shop,
                shopLocation,
                category,
                request.name().trim(),
                request.description().trim(),
                request.rentalRate(),
                request.rentalRateUnit(),
                request.refundableDeposit(),
                request.totalQuantity()
        );
    }

    private RentalItem createLenderOwnedItem(
            AuthenticatedUserPrincipal principal,
            CreateRentalItemRequest request,
            ItemCategory category
    ) {
        if (!principal.roles().contains(RoleCode.INDIVIDUAL_LENDER)) {
            throw new RentalItemAccessDeniedException(
                    "Only Individual Lenders can create individual lender rental items.");
        }
        if (request.shopId() != null || request.shopLocationId() != null) {
            throw new RentalItemValidationException(
                    "Individual lender items cannot be assigned to a shop or shop location.",
                    Map.of("shopId", "Individual lender items must not specify a shop.")
            );
        }

        ProviderProfile lenderProfile = providerProfileRepository
                .findByUserIdAndProviderType(principal.userId(), ProviderType.INDIVIDUAL_LENDER)
                .orElseThrow(() -> new ProviderNotApprovedException(
                        "Complete your Individual Lender provider profile before adding rental items."));

        if (request.providerProfileId() != null
                && !request.providerProfileId().equals(lenderProfile.getId())) {
            throw new RentalItemAccessDeniedException(
                    "You can only create rental items under your own provider profile.");
        }

        return RentalItem.forIndividualLender(
                lenderProfile,
                category,
                request.name().trim(),
                request.description().trim(),
                request.rentalRate(),
                request.rentalRateUnit(),
                request.refundableDeposit(),
                request.totalQuantity()
        );
    }

    private ShopLocation resolveActiveShopLocation(Shop shop, UUID shopLocationId) {
        ShopLocation location = shopLocationRepository.findByIdAndShopId(shopLocationId, shop.getId())
                .orElseThrow(ShopLocationNotFoundException::new);
        if (!location.isActive()) {
            throw new RentalItemValidationException(
                    "Selected shop location is inactive.",
                    Map.of("shopLocationId", "Choose an active branch location.")
            );
        }
        return location;
    }

    private RentalItemCondition upsertBaselineCondition(RentalItem item, ItemConditionRequest request) {
        RentalItemCondition condition = conditionRepository
                .findByRentalItemIdAndRecordType(item.getId(), ConditionRecordType.BASELINE)
                .orElseGet(() -> new RentalItemCondition(
                        item,
                        ConditionRecordType.BASELINE,
                        null,
                        null,
                        null,
                        null
                ));

        condition.updateDetails(
                normalizeOptional(request.preExistingDamage()),
                normalizeOptional(request.wearAndTear()),
                normalizeOptional(request.missingAccessories()),
                normalizeOptional(request.specialNotes())
        );
        return conditionRepository.saveAndFlush(condition);
    }

    private RentalItemResponse toDetailedResponse(RentalItem item) {
        RentalItemCondition condition = conditionRepository
                .findByRentalItemIdAndRecordType(item.getId(), ConditionRecordType.BASELINE)
                .orElse(null);

        List<RentalItemImageResponse> images = imageRepository
                .findAllByRentalItemIdOrderBySortOrderAscUploadedAtAsc(item.getId())
                .stream()
                .map(img -> RentalItemImageResponse.from(
                        img,
                        objectStorageService.generatePresignedGetUrl(img.getObjectKey())))
                .toList();

        return RentalItemResponse.from(item, condition, images);
    }

    private void requireActiveAccount(AuthenticatedUserPrincipal principal) {
        User user = userRepository.findWithRolesById(principal.userId())
                .orElseThrow(() -> new RentalItemAccessDeniedException("Account is not active."));
        if (!user.isActive()) {
            throw new RentalItemAccessDeniedException("Inactive accounts cannot manage rental items.");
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
