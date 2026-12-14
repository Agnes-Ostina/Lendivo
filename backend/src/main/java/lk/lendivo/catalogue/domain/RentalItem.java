package lk.lendivo.catalogue.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lk.lendivo.identity.domain.User;
import lk.lendivo.provider.domain.ProviderProfile;
import lk.lendivo.shop.domain.Shop;
import lk.lendivo.shop.domain.ShopLocation;

@Entity
@Table(name = "rental_items")
public class RentalItem {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "owner_type", nullable = false, updatable = false, length = 30)
    private RentalItemOwnerType ownerType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "shop_id", updatable = false)
    private Shop shop;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "shop_location_id")
    private ShopLocation shopLocation;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "provider_profile_id", updatable = false)
    private ProviderProfile providerProfile;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private ItemCategory category;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "description", nullable = false, length = 3000)
    private String description;

    @Column(name = "rental_rate", nullable = false, precision = 12, scale = 2)
    private BigDecimal rentalRate;

    @Enumerated(EnumType.STRING)
    @Column(name = "rental_rate_unit", nullable = false, length = 20)
    private RentalRateUnit rentalRateUnit;

    @Column(name = "refundable_deposit", nullable = false, precision = 12, scale = 2)
    private BigDecimal refundableDeposit;

    @Column(name = "total_quantity", nullable = false)
    private int totalQuantity;

    @Enumerated(EnumType.STRING)
    @Column(name = "listing_status", nullable = false, length = 20)
    private ListingStatus listingStatus = ListingStatus.DRAFT;

    @Column(name = "moderation_reason", length = 1000)
    private String moderationReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "moderated_by_user_id")
    private User moderatedByUser;

    @Column(name = "moderated_at")
    private Instant moderatedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected RentalItem() {
    }

    public static RentalItem forShop(
            Shop shop,
            ShopLocation shopLocation,
            ItemCategory category,
            String name,
            String description,
            BigDecimal rentalRate,
            RentalRateUnit rentalRateUnit,
            BigDecimal refundableDeposit,
            int totalQuantity
    ) {
        RentalItem item = new RentalItem();
        item.ownerType = RentalItemOwnerType.SHOP;
        item.shop = shop;
        item.shopLocation = shopLocation;
        item.providerProfile = null;
        item.category = category;
        item.name = name;
        item.description = description;
        item.rentalRate = rentalRate;
        item.rentalRateUnit = rentalRateUnit;
        item.refundableDeposit = refundableDeposit;
        item.totalQuantity = totalQuantity;
        item.listingStatus = ListingStatus.DRAFT;
        return item;
    }

    public static RentalItem forIndividualLender(
            ProviderProfile providerProfile,
            ItemCategory category,
            String name,
            String description,
            BigDecimal rentalRate,
            RentalRateUnit rentalRateUnit,
            BigDecimal refundableDeposit,
            int totalQuantity
    ) {
        RentalItem item = new RentalItem();
        item.ownerType = RentalItemOwnerType.INDIVIDUAL_LENDER;
        item.shop = null;
        item.shopLocation = null;
        item.providerProfile = providerProfile;
        item.category = category;
        item.name = name;
        item.description = description;
        item.rentalRate = rentalRate;
        item.rentalRateUnit = rentalRateUnit;
        item.refundableDeposit = refundableDeposit;
        item.totalQuantity = totalQuantity;
        item.listingStatus = ListingStatus.DRAFT;
        return item;
    }

    @PrePersist
    void prePersist() {
        Instant now = Instant.now();
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        if (this.updatedAt == null) {
            this.updatedAt = now;
        }
        if (this.listingStatus == null) {
            this.listingStatus = ListingStatus.DRAFT;
        }
    }

    @PreUpdate
    void preUpdate() {
        this.updatedAt = Instant.now();
    }

    public void updateDetails(
            ItemCategory category,
            ShopLocation shopLocation,
            String name,
            String description,
            BigDecimal rentalRate,
            RentalRateUnit rentalRateUnit,
            BigDecimal refundableDeposit,
            int totalQuantity
    ) {
        this.category = category;
        if (this.ownerType == RentalItemOwnerType.SHOP) {
            this.shopLocation = shopLocation;
        }
        this.name = name;
        this.description = description;
        this.rentalRate = rentalRate;
        this.rentalRateUnit = rentalRateUnit;
        this.refundableDeposit = refundableDeposit;
        this.totalQuantity = totalQuantity;
    }

    public void publish() {
        this.listingStatus = ListingStatus.PUBLISHED;
    }

    public void unpublish() {
        this.listingStatus = ListingStatus.UNPUBLISHED;
    }

    public void deactivateByAdmin(User adminActor, String reason) {
        this.listingStatus = ListingStatus.DEACTIVATED;
        this.moderationReason = reason;
        this.moderatedByUser = adminActor;
        this.moderatedAt = Instant.now();
    }

    public void reactivateByAdmin(User adminActor, String reason) {
        this.listingStatus = ListingStatus.UNPUBLISHED;
        this.moderationReason = reason;
        this.moderatedByUser = adminActor;
        this.moderatedAt = Instant.now();
    }

    public UUID resolveOwnerUserId() {
        if (ownerType == RentalItemOwnerType.SHOP && shop != null) {
            return shop.getProviderProfile().getUser().getId();
        }
        if (ownerType == RentalItemOwnerType.INDIVIDUAL_LENDER && providerProfile != null) {
            return providerProfile.getUser().getId();
        }
        throw new IllegalStateException("Rental item has invalid ownership state.");
    }

    public UUID getId() {
        return id;
    }

    public RentalItemOwnerType getOwnerType() {
        return ownerType;
    }

    public Shop getShop() {
        return shop;
    }

    public ShopLocation getShopLocation() {
        return shopLocation;
    }

    public ProviderProfile getProviderProfile() {
        return providerProfile;
    }

    public ItemCategory getCategory() {
        return category;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public BigDecimal getRentalRate() {
        return rentalRate;
    }

    public RentalRateUnit getRentalRateUnit() {
        return rentalRateUnit;
    }

    public BigDecimal getRefundableDeposit() {
        return refundableDeposit;
    }

    public int getTotalQuantity() {
        return totalQuantity;
    }

    public ListingStatus getListingStatus() {
        return listingStatus;
    }

    public String getModerationReason() {
        return moderationReason;
    }

    public User getModeratedByUser() {
        return moderatedByUser;
    }

    public Instant getModeratedAt() {
        return moderatedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
