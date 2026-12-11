package lk.lendivo.marketplace.service;

import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import lk.lendivo.catalogue.domain.ItemCategory;
import lk.lendivo.catalogue.domain.ListingStatus;
import lk.lendivo.catalogue.domain.RentalItem;
import lk.lendivo.catalogue.domain.RentalItemOwnerType;
import lk.lendivo.identity.domain.User;
import lk.lendivo.provider.domain.ProviderProfile;
import lk.lendivo.provider.domain.VerificationStatus;
import lk.lendivo.shop.domain.Shop;
import lk.lendivo.shop.domain.ShopLocation;
import lk.lendivo.shop.domain.ShopStatus;
import org.springframework.data.jpa.domain.Specification;

final class MarketplaceItemSpecifications {

    private static final String ACTIVE_ACCOUNT_STATUS = "ACTIVE";

    private MarketplaceItemSpecifications() {
    }

    static Specification<RentalItem> publicDiscoverySpec(
            String keyword,
            Long categoryId,
            RentalItemOwnerType providerType,
            String location,
            BigDecimal minPrice,
            BigDecimal maxPrice
    ) {
        return (root, query, cb) -> {
            Join<RentalItem, ItemCategory> category = root.join("category", JoinType.INNER);
            Join<RentalItem, Shop> shop = root.join("shop", JoinType.LEFT);
            Join<Shop, ProviderProfile> shopProvider = shop.join("providerProfile", JoinType.LEFT);
            Join<ProviderProfile, User> shopUser = shopProvider.join("user", JoinType.LEFT);
            Join<RentalItem, ShopLocation> shopLocation = root.join("shopLocation", JoinType.LEFT);

            Join<RentalItem, ProviderProfile> lenderProvider = root.join("providerProfile", JoinType.LEFT);
            Join<ProviderProfile, User> lenderUser = lenderProvider.join("user", JoinType.LEFT);

            List<Predicate> predicates = new ArrayList<>();

            // 1. Strict visibility: published item + active category
            predicates.add(cb.equal(root.get("listingStatus"), ListingStatus.PUBLISHED));
            predicates.add(cb.isTrue(category.get("active")));

            // 2. Owner eligibility: active shop/location + approved provider + active user account
            Predicate eligibleShopOwner = cb.and(
                    cb.equal(root.get("ownerType"), RentalItemOwnerType.SHOP),
                    cb.equal(shop.get("status"), ShopStatus.ACTIVE),
                    cb.or(
                            cb.isNull(root.get("shopLocation")),
                            cb.equal(shopLocation.get("status"), ShopStatus.ACTIVE)
                    ),
                    cb.equal(shopProvider.get("verificationStatus"), VerificationStatus.APPROVED),
                    cb.equal(cb.upper(shopUser.get("accountStatus")), ACTIVE_ACCOUNT_STATUS)
            );

            Predicate eligibleIndividualLender = cb.and(
                    cb.equal(root.get("ownerType"), RentalItemOwnerType.INDIVIDUAL_LENDER),
                    cb.equal(lenderProvider.get("verificationStatus"), VerificationStatus.APPROVED),
                    cb.equal(cb.upper(lenderUser.get("accountStatus")), ACTIVE_ACCOUNT_STATUS)
            );

            predicates.add(cb.or(eligibleShopOwner, eligibleIndividualLender));

            // 3. Keyword search (case-insensitive partial match across name and description)
            if (keyword != null) {
                String pattern = toContainsPattern(keyword);
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern, '\\'),
                        cb.like(cb.lower(root.get("description")), pattern, '\\')
                ));
            }

            // 4. Category filter
            if (categoryId != null) {
                predicates.add(cb.equal(category.get("id"), categoryId));
            }

            // 5. Provider type filter
            if (providerType != null) {
                predicates.add(cb.equal(root.get("ownerType"), providerType));
            }

            // 6. Location filter across both shop locations (with provider fallback) and individual lenders
            if (location != null) {
                String pattern = toContainsPattern(location);
                Predicate shopLocationMatch = cb.and(
                        cb.equal(root.get("ownerType"), RentalItemOwnerType.SHOP),
                        cb.or(
                                cb.and(
                                        cb.isNotNull(root.get("shopLocation")),
                                        cb.or(
                                                cb.like(cb.lower(shopLocation.get("city")), pattern, '\\'),
                                                cb.like(cb.lower(shopLocation.get("district")), pattern, '\\'),
                                                cb.like(cb.lower(shopLocation.get("locationName")), pattern, '\\')
                                        )
                                ),
                                cb.and(
                                        cb.isNull(root.get("shopLocation")),
                                        cb.or(
                                                cb.like(cb.lower(shopProvider.get("city")), pattern, '\\'),
                                                cb.like(cb.lower(shopProvider.get("district")), pattern, '\\')
                                        )
                                )
                        )
                );

                Predicate lenderLocationMatch = cb.and(
                        cb.equal(root.get("ownerType"), RentalItemOwnerType.INDIVIDUAL_LENDER),
                        cb.or(
                                cb.like(cb.lower(lenderProvider.get("city")), pattern, '\\'),
                                cb.like(cb.lower(lenderProvider.get("district")), pattern, '\\')
                        )
                );

                predicates.add(cb.or(shopLocationMatch, lenderLocationMatch));
            }

            // 7. Price range filters
            if (minPrice != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("rentalRate"), minPrice));
            }
            if (maxPrice != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("rentalRate"), maxPrice));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    private static String toContainsPattern(String raw) {
        String escaped = raw.toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
