package lk.lendivo.relocation.domain;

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
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lk.lendivo.catalogue.domain.ItemCategory;
import lk.lendivo.catalogue.domain.RentalItem;
import lk.lendivo.identity.domain.User;
import lk.lendivo.provider.domain.ProviderProfile;
import lk.lendivo.shop.domain.Shop;

@Entity
@Table(name = "relocation_submissions")
public class RelocationSubmission {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "submission_reference", nullable = false, updatable = false, unique = true, length = 40)
    private String submissionReference;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "seller_user_id", nullable = false, updatable = false)
    private User sellerUser;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "seller_profile_id")
    private ProviderProfile sellerProfile;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "assigned_shop_id", nullable = false, updatable = false)
    private Shop assignedShop;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private ItemCategory category;

    @Column(name = "item_title", nullable = false, length = 150)
    private String itemTitle;

    @Column(name = "item_description", nullable = false, length = 3000)
    private String itemDescription;

    @Column(name = "brand_or_model", length = 120)
    private String brandOrModel;

    @Enumerated(EnumType.STRING)
    @Column(name = "item_condition", nullable = false, length = 30)
    private RelocationItemCondition itemCondition;

    @Column(name = "existing_defects", length = 1500)
    private String existingDefects;

    @Column(name = "condition_notes", length = 1500)
    private String conditionNotes;

    @Column(name = "expected_selling_price", precision = 12, scale = 2)
    private BigDecimal expectedSellingPrice;

    @Column(name = "currency", nullable = false, length = 10)
    private String currency = "LKR";

    @Column(name = "contact_name", nullable = false, length = 150)
    private String contactName;

    @Column(name = "contact_phone", nullable = false, length = 30)
    private String contactPhone;

    @Enumerated(EnumType.STRING)
    @Column(name = "preferred_contact_method", nullable = false, length = 20)
    private PreferredContactMethod preferredContactMethod = PreferredContactMethod.PHONE;

    @Column(name = "collection_address", nullable = false, length = 500)
    private String collectionAddress;

    @Column(name = "collection_city", nullable = false, length = 100)
    private String collectionCity;

    @Column(name = "collection_instructions", length = 1000)
    private String collectionInstructions;

    @Column(name = "additional_notes", length = 1500)
    private String additionalNotes;

    @Column(name = "latest_info_request", length = 1500)
    private String latestInfoRequest;

    @Column(name = "latest_seller_response", length = 1500)
    private String latestSellerResponse;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 40)
    private RelocationSubmissionStatus status = RelocationSubmissionStatus.SUBMITTED;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "converted_rental_item_id", unique = true)
    private RentalItem convertedRentalItem;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "converted_by_user_id")
    private User convertedByUser;

    @Column(name = "converted_at")
    private Instant convertedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected RelocationSubmission() {
    }

    public RelocationSubmission(
            String submissionReference,
            User sellerUser,
            ProviderProfile sellerProfile,
            Shop assignedShop,
            ItemCategory category,
            String itemTitle,
            String itemDescription,
            String brandOrModel,
            RelocationItemCondition itemCondition,
            String existingDefects,
            String conditionNotes,
            BigDecimal expectedSellingPrice,
            String currency,
            String contactName,
            String contactPhone,
            PreferredContactMethod preferredContactMethod,
            String collectionAddress,
            String collectionCity,
            String collectionInstructions,
            String additionalNotes
    ) {
        this.submissionReference = submissionReference;
        this.sellerUser = sellerUser;
        this.sellerProfile = sellerProfile;
        this.assignedShop = assignedShop;
        this.category = category;
        this.itemTitle = itemTitle;
        this.itemDescription = itemDescription;
        this.brandOrModel = brandOrModel;
        this.itemCondition = itemCondition;
        this.existingDefects = existingDefects;
        this.conditionNotes = conditionNotes;
        this.expectedSellingPrice = expectedSellingPrice;
        this.currency = currency;
        this.contactName = contactName;
        this.contactPhone = contactPhone;
        this.preferredContactMethod = preferredContactMethod;
        this.collectionAddress = collectionAddress;
        this.collectionCity = collectionCity;
        this.collectionInstructions = collectionInstructions;
        this.additionalNotes = additionalNotes;
        this.status = RelocationSubmissionStatus.SUBMITTED;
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
        if (this.status == null) {
            this.status = RelocationSubmissionStatus.SUBMITTED;
        }
    }

    @PreUpdate
    void preUpdate() {
        this.updatedAt = Instant.now();
    }

    public void updateSellerDetails(
            ItemCategory category,
            String itemTitle,
            String itemDescription,
            String brandOrModel,
            RelocationItemCondition itemCondition,
            String existingDefects,
            String conditionNotes,
            BigDecimal expectedSellingPrice,
            String contactName,
            String contactPhone,
            PreferredContactMethod preferredContactMethod,
            String collectionAddress,
            String collectionCity,
            String collectionInstructions,
            String additionalNotes
    ) {
        this.category = category;
        this.itemTitle = itemTitle;
        this.itemDescription = itemDescription;
        this.brandOrModel = brandOrModel;
        this.itemCondition = itemCondition;
        this.existingDefects = existingDefects;
        this.conditionNotes = conditionNotes;
        this.expectedSellingPrice = expectedSellingPrice;
        this.contactName = contactName;
        this.contactPhone = contactPhone;
        this.preferredContactMethod = preferredContactMethod;
        this.collectionAddress = collectionAddress;
        this.collectionCity = collectionCity;
        this.collectionInstructions = collectionInstructions;
        this.additionalNotes = additionalNotes;
    }

    public void transitionTo(RelocationSubmissionStatus nextStatus) {
        this.status = nextStatus;
    }

    public void recordInfoRequest(String message) {
        this.latestInfoRequest = message;
    }

    public void recordSellerResponse(String responseMessage) {
        this.latestSellerResponse = responseMessage;
    }

    public void markConvertedToInventory(RentalItem rentalItem, User actor) {
        this.convertedRentalItem = rentalItem;
        this.convertedByUser = actor;
        this.convertedAt = Instant.now();
        this.status = RelocationSubmissionStatus.COMPLETED;
    }

    public UUID getId() {
        return id;
    }

    public String getSubmissionReference() {
        return submissionReference;
    }

    public User getSellerUser() {
        return sellerUser;
    }

    public ProviderProfile getSellerProfile() {
        return sellerProfile;
    }

    public Shop getAssignedShop() {
        return assignedShop;
    }

    public ItemCategory getCategory() {
        return category;
    }

    public String getItemTitle() {
        return itemTitle;
    }

    public String getItemDescription() {
        return itemDescription;
    }

    public String getBrandOrModel() {
        return brandOrModel;
    }

    public RelocationItemCondition getItemCondition() {
        return itemCondition;
    }

    public String getExistingDefects() {
        return existingDefects;
    }

    public String getConditionNotes() {
        return conditionNotes;
    }

    public BigDecimal getExpectedSellingPrice() {
        return expectedSellingPrice;
    }

    public String getCurrency() {
        return currency;
    }

    public String getContactName() {
        return contactName;
    }

    public String getContactPhone() {
        return contactPhone;
    }

    public PreferredContactMethod getPreferredContactMethod() {
        return preferredContactMethod;
    }

    public String getCollectionAddress() {
        return collectionAddress;
    }

    public String getCollectionCity() {
        return collectionCity;
    }

    public String getCollectionInstructions() {
        return collectionInstructions;
    }

    public String getAdditionalNotes() {
        return additionalNotes;
    }

    public String getLatestInfoRequest() {
        return latestInfoRequest;
    }

    public String getLatestSellerResponse() {
        return latestSellerResponse;
    }

    public RelocationSubmissionStatus getStatus() {
        return status;
    }

    public RentalItem getConvertedRentalItem() {
        return convertedRentalItem;
    }

    public User getConvertedByUser() {
        return convertedByUser;
    }

    public Instant getConvertedAt() {
        return convertedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
