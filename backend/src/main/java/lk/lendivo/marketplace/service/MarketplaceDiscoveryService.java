package lk.lendivo.marketplace.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lk.lendivo.catalogue.domain.ConditionRecordType;
import lk.lendivo.catalogue.domain.ListingStatus;
import lk.lendivo.catalogue.domain.RentalItem;
import lk.lendivo.catalogue.domain.RentalItemCondition;
import lk.lendivo.catalogue.domain.RentalItemImage;
import lk.lendivo.catalogue.domain.RentalItemOwnerType;
import lk.lendivo.catalogue.repository.RentalItemConditionRepository;
import lk.lendivo.catalogue.repository.RentalItemImageRepository;
import lk.lendivo.catalogue.repository.RentalItemRepository;
import lk.lendivo.marketplace.exception.MarketplaceItemNotFoundException;
import lk.lendivo.marketplace.exception.MarketplaceValidationException;
import lk.lendivo.marketplace.web.dto.MarketplaceConditionSummary;
import lk.lendivo.marketplace.web.dto.MarketplaceItemCardResponse;
import lk.lendivo.marketplace.web.dto.MarketplaceItemDetailResponse;
import lk.lendivo.marketplace.web.dto.MarketplaceItemImageResponse;
import lk.lendivo.marketplace.web.dto.MarketplacePageResponse;
import lk.lendivo.marketplace.web.dto.MarketplaceProviderDetail;
import lk.lendivo.marketplace.web.dto.MarketplaceProviderSummary;
import lk.lendivo.marketplace.web.dto.MarketplaceSortOption;
import lk.lendivo.provider.domain.ProviderProfile;
import lk.lendivo.shop.domain.Shop;
import lk.lendivo.shop.domain.ShopLocation;
import lk.lendivo.storage.ObjectStorageService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MarketplaceDiscoveryService {

    public static final int DEFAULT_PAGE = 0;
    public static final int DEFAULT_PAGE_SIZE = 12;
    public static final int MAX_PAGE_SIZE = 50;
    private static final int MAX_KEYWORD_LENGTH = 120;
    private static final int MAX_LOCATION_LENGTH = 100;
    private static final int SHORT_DESCRIPTION_LIMIT = 160;
    private static final String AVAILABILITY_DISCLAIMER =
            "Listed quantity reflects total provider inventory. Date-wise availability and reservation confirmation are not yet enabled.";

    private final RentalItemRepository rentalItemRepository;
    private final RentalItemImageRepository imageRepository;
    private final RentalItemConditionRepository conditionRepository;
    private final ObjectStorageService objectStorageService;

    public MarketplaceDiscoveryService(
            RentalItemRepository rentalItemRepository,
            RentalItemImageRepository imageRepository,
            RentalItemConditionRepository conditionRepository,
            ObjectStorageService objectStorageService
    ) {
        this.rentalItemRepository = rentalItemRepository;
        this.imageRepository = imageRepository;
        this.conditionRepository = conditionRepository;
        this.objectStorageService = objectStorageService;
    }

    @Transactional(readOnly = true)
    public MarketplacePageResponse<MarketplaceItemCardResponse> searchItems(
            String rawQuery,
            Long categoryId,
            String rawProviderType,
            String rawLocation,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            String rawSort,
            Integer rawPage,
            Integer rawSize
    ) {
        Map<String, String> errors = new LinkedHashMap<>();

        String keyword = normalizeSearchTerm(rawQuery);
        if (keyword != null && keyword.length() > MAX_KEYWORD_LENGTH) {
            errors.put("q", "Search query must not exceed " + MAX_KEYWORD_LENGTH + " characters.");
        }

        if (categoryId != null && categoryId <= 0) {
            errors.put("categoryId", "Category ID must be a positive number.");
        }

        RentalItemOwnerType providerType = parseProviderType(rawProviderType, errors);

        String location = normalizeSearchTerm(rawLocation);
        if (location != null && location.length() > MAX_LOCATION_LENGTH) {
            errors.put("location", "Location filter must not exceed " + MAX_LOCATION_LENGTH + " characters.");
        }

        if (minPrice != null && minPrice.compareTo(BigDecimal.ZERO) < 0) {
            errors.put("minPrice", "Minimum price cannot be negative.");
        }
        if (maxPrice != null && maxPrice.compareTo(BigDecimal.ZERO) < 0) {
            errors.put("maxPrice", "Maximum price cannot be negative.");
        }
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            errors.put("maxPrice", "Maximum price must be greater than or equal to minimum price.");
        }

        MarketplaceSortOption sortOption = parseSortOption(rawSort, errors);

        int page = rawPage == null ? DEFAULT_PAGE : rawPage;
        if (page < 0) {
            errors.put("page", "Page number must be 0 or greater.");
        }

        int size = rawSize == null ? DEFAULT_PAGE_SIZE : rawSize;
        if (size < 1 || size > MAX_PAGE_SIZE) {
            errors.put("size", "Page size must be between 1 and " + MAX_PAGE_SIZE + ".");
        }

        if (!errors.isEmpty()) {
            throw new MarketplaceValidationException("Invalid marketplace search parameters.", errors);
        }

        Pageable pageable = PageRequest.of(page, size, toSpringSort(sortOption));
        Specification<RentalItem> spec = MarketplaceItemSpecifications.publicDiscoverySpec(
                keyword,
                categoryId,
                providerType,
                location,
                minPrice,
                maxPrice
        );

        Page<RentalItem> resultPage = rentalItemRepository.findAll(spec, pageable);
        List<RentalItem> pageItems = resultPage.getContent();

        if (pageItems.isEmpty()) {
            return new MarketplacePageResponse<>(
                    List.of(),
                    resultPage.getNumber(),
                    resultPage.getSize(),
                    resultPage.getTotalElements(),
                    resultPage.getTotalPages(),
                    resultPage.hasNext(),
                    resultPage.hasPrevious()
            );
        }

        List<UUID> itemIds = pageItems.stream().map(RentalItem::getId).toList();

        // Batch-load images and baseline conditions in 2 queries (zero N+1 queries)
        Map<UUID, List<RentalItemImage>> imagesByItemId = imageRepository
                .findAllByRentalItemIdInOrderByRentalItemIdAscSortOrderAscUploadedAtAsc(itemIds)
                .stream()
                .collect(Collectors.groupingBy(img -> img.getRentalItem().getId()));

        Map<UUID, RentalItemCondition> conditionsByItemId = conditionRepository
                .findAllByRentalItemIdInAndRecordType(itemIds, ConditionRecordType.BASELINE)
                .stream()
                .collect(Collectors.toMap(
                        c -> c.getRentalItem().getId(),
                        c -> c,
                        (first, ignored) -> first
                ));

        List<MarketplaceItemCardResponse> cards = new ArrayList<>(pageItems.size());
        for (RentalItem item : pageItems) {
            List<RentalItemImage> itemImages = imagesByItemId.getOrDefault(item.getId(), List.of());
            String primaryImageUrl = itemImages.isEmpty()
                    ? null
                    : objectStorageService.generatePresignedGetUrl(itemImages.get(0).getObjectKey());
            RentalItemCondition condition = conditionsByItemId.get(item.getId());
            cards.add(toCardResponse(item, primaryImageUrl, itemImages.size(), condition));
        }

        return new MarketplacePageResponse<>(
                cards,
                resultPage.getNumber(),
                resultPage.getSize(),
                resultPage.getTotalElements(),
                resultPage.getTotalPages(),
                resultPage.hasNext(),
                resultPage.hasPrevious()
        );
    }

    @Transactional(readOnly = true)
    public MarketplaceItemDetailResponse getPublicItemDetail(UUID itemId) {
        RentalItem item = rentalItemRepository.findWithDetailsById(itemId)
                .filter(this::isPubliclyEligible)
                .orElseThrow(MarketplaceItemNotFoundException::new);

        RentalItemCondition condition = conditionRepository
                .findByRentalItemIdAndRecordType(item.getId(), ConditionRecordType.BASELINE)
                .orElse(null);

        List<MarketplaceItemImageResponse> images = imageRepository
                .findAllByRentalItemIdOrderBySortOrderAscUploadedAtAsc(item.getId())
                .stream()
                .map(img -> MarketplaceItemImageResponse.from(
                        img,
                        objectStorageService.generatePresignedGetUrl(img.getObjectKey())))
                .toList();

        return toDetailResponse(item, condition, images);
    }

    private boolean isPubliclyEligible(RentalItem item) {
        if (item.getListingStatus() != ListingStatus.PUBLISHED) {
            return false;
        }
        if (item.getCategory() == null || !item.getCategory().isActive()) {
            return false;
        }
        if (item.getOwnerType() == RentalItemOwnerType.SHOP) {
            Shop shop = item.getShop();
            if (shop == null || !shop.isActive()) {
                return false;
            }
            if (item.getShopLocation() != null && !item.getShopLocation().isActive()) {
                return false;
            }
            ProviderProfile profile = shop.getProviderProfile();
            return profile != null
                    && profile.isEligibleToPublishListings()
                    && profile.getUser() != null
                    && profile.getUser().isActive();
        }
        if (item.getOwnerType() == RentalItemOwnerType.INDIVIDUAL_LENDER) {
            ProviderProfile profile = item.getProviderProfile();
            return profile != null
                    && profile.isEligibleToPublishListings()
                    && profile.getUser() != null
                    && profile.getUser().isActive();
        }
        return false;
    }

    private MarketplaceItemCardResponse toCardResponse(
            RentalItem item,
            String primaryImageUrl,
            int imageCount,
            RentalItemCondition condition
    ) {
        ProviderLocationInfo locationInfo = resolvePublicProviderLocation(item);
        MarketplaceProviderSummary providerSummary = new MarketplaceProviderSummary(
                item.getOwnerType(),
                locationInfo.displayName(),
                locationInfo.city(),
                locationInfo.district(),
                locationInfo.providerLocationLabel(),
                true
        );

        return new MarketplaceItemCardResponse(
                item.getId(),
                item.getName(),
                truncateDescription(item.getDescription()),
                item.getCategory().getId(),
                item.getCategory().getName(),
                item.getRentalRate(),
                item.getRentalRateUnit(),
                item.getRefundableDeposit(),
                item.getTotalQuantity(),
                locationInfo.itemLocationLabel(),
                primaryImageUrl,
                imageCount,
                providerSummary,
                MarketplaceConditionSummary.from(condition),
                item.getCreatedAt()
        );
    }

    private MarketplaceItemDetailResponse toDetailResponse(
            RentalItem item,
            RentalItemCondition condition,
            List<MarketplaceItemImageResponse> images
    ) {
        ProviderLocationInfo locationInfo = resolvePublicProviderLocation(item);
        MarketplaceProviderDetail providerDetail = new MarketplaceProviderDetail(
                item.getOwnerType(),
                locationInfo.displayName(),
                locationInfo.description(),
                locationInfo.city(),
                locationInfo.district(),
                locationInfo.providerLocationLabel(),
                locationInfo.branchName(),
                locationInfo.operatingHours(),
                locationInfo.rentalTerms(),
                true
        );

        return new MarketplaceItemDetailResponse(
                item.getId(),
                item.getName(),
                item.getDescription(),
                item.getCategory().getId(),
                item.getCategory().getName(),
                item.getRentalRate(),
                item.getRentalRateUnit(),
                item.getRefundableDeposit(),
                item.getTotalQuantity(),
                AVAILABILITY_DISCLAIMER,
                locationInfo.itemLocationLabel(),
                images,
                MarketplaceConditionSummary.from(condition),
                providerDetail,
                item.getCreatedAt(),
                item.getUpdatedAt()
        );
    }

    private ProviderLocationInfo resolvePublicProviderLocation(RentalItem item) {
        if (item.getOwnerType() == RentalItemOwnerType.SHOP && item.getShop() != null) {
            Shop shop = item.getShop();
            ProviderProfile profile = shop.getProviderProfile();
            ShopLocation branch = item.getShopLocation();

            String city = branch != null ? branch.getCity() : profile.getCity();
            String district = branch != null ? branch.getDistrict() : profile.getDistrict();
            String cityDistrict = formatCityDistrict(city, district);
            String itemLocation = branch != null
                    ? branch.getLocationName() + " (" + cityDistrict + ")"
                    : cityDistrict;

            return new ProviderLocationInfo(
                    shop.getName(),
                    shop.getDescription() != null && !shop.getDescription().isBlank()
                            ? shop.getDescription()
                            : profile.getDescription(),
                    city,
                    district,
                    cityDistrict,
                    itemLocation,
                    branch != null ? branch.getLocationName() : null,
                    branch != null ? branch.getOperatingHours() : null,
                    shop.getRentalTerms()
            );
        }

        ProviderProfile lender = item.getProviderProfile();
        String cityDistrict = formatCityDistrict(lender.getCity(), lender.getDistrict());
        return new ProviderLocationInfo(
                lender.getDisplayName(),
                lender.getDescription(),
                lender.getCity(),
                lender.getDistrict(),
                cityDistrict,
                cityDistrict,
                null,
                null,
                null
        );
    }

    private static String formatCityDistrict(String city, String district) {
        if (city == null || city.isBlank()) {
            return district == null ? "" : district;
        }
        if (district == null || district.isBlank() || city.equalsIgnoreCase(district)) {
            return city;
        }
        return city + ", " + district;
    }

    private static String truncateDescription(String description) {
        if (description == null) {
            return "";
        }
        String trimmed = description.trim();
        if (trimmed.length() <= SHORT_DESCRIPTION_LIMIT) {
            return trimmed;
        }
        return trimmed.substring(0, SHORT_DESCRIPTION_LIMIT - 3).trim() + "...";
    }

    private static String normalizeSearchTerm(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static RentalItemOwnerType parseProviderType(String raw, Map<String, String> errors) {
        String normalized = normalizeSearchTerm(raw);
        if (normalized == null || normalized.equalsIgnoreCase("ALL")) {
            return null;
        }
        String upper = normalized.toUpperCase(Locale.ROOT);
        if (upper.equals("SHOP") || upper.equals("SHOP_OWNER")) {
            return RentalItemOwnerType.SHOP;
        }
        if (upper.equals("INDIVIDUAL_LENDER")) {
            return RentalItemOwnerType.INDIVIDUAL_LENDER;
        }
        errors.put("providerType", "Supported provider types are ALL, SHOP, or INDIVIDUAL_LENDER.");
        return null;
    }

    private static MarketplaceSortOption parseSortOption(String raw, Map<String, String> errors) {
        String normalized = normalizeSearchTerm(raw);
        if (normalized == null) {
            return MarketplaceSortOption.NEWEST;
        }
        try {
            return MarketplaceSortOption.valueOf(normalized.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            errors.put("sort", "Supported sort options are NEWEST, PRICE_ASC, or PRICE_DESC.");
            return MarketplaceSortOption.NEWEST;
        }
    }

    private static Sort toSpringSort(MarketplaceSortOption sortOption) {
        return switch (sortOption) {
            case PRICE_ASC -> Sort.by(
                    Sort.Order.asc("rentalRate"),
                    Sort.Order.desc("createdAt"),
                    Sort.Order.desc("id")
            );
            case PRICE_DESC -> Sort.by(
                    Sort.Order.desc("rentalRate"),
                    Sort.Order.desc("createdAt"),
                    Sort.Order.desc("id")
            );
            case NEWEST -> Sort.by(
                    Sort.Order.desc("createdAt"),
                    Sort.Order.desc("id")
            );
        };
    }

    private record ProviderLocationInfo(
            String displayName,
            String description,
            String city,
            String district,
            String providerLocationLabel,
            String itemLocationLabel,
            String branchName,
            String operatingHours,
            String rentalTerms
    ) {
    }
}
