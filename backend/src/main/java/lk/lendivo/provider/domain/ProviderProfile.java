package lk.lendivo.provider.domain;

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
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.UUID;
import lk.lendivo.identity.domain.User;

@Entity
@Table(
        name = "provider_profiles",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uq_provider_profiles_user_type",
                        columnNames = {"user_id", "provider_type"}
                )
        }
)
public class ProviderProfile {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "provider_type", nullable = false, updatable = false, length = 30)
    private ProviderType providerType;

    @Column(name = "display_name", nullable = false, length = 150)
    private String displayName;

    @Column(name = "contact_person_name", length = 150)
    private String contactPersonName;

    @Column(name = "contact_email", nullable = false, length = 255)
    private String contactEmail;

    @Column(name = "contact_phone", nullable = false, length = 30)
    private String contactPhone;

    @Column(name = "address_line", nullable = false, length = 255)
    private String addressLine;

    @Column(name = "city", nullable = false, length = 100)
    private String city;

    @Column(name = "district", nullable = false, length = 100)
    private String district;

    @Column(name = "postal_code", length = 20)
    private String postalCode;

    @Column(name = "description", length = 1000)
    private String description;

    @Column(name = "nic_number", length = 20)
    private String nicNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "verification_status", nullable = false, length = 20)
    private VerificationStatus verificationStatus;

    @Column(name = "verification_note", length = 1000)
    private String verificationNote;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "verified_by_user_id")
    private User verifiedByUser;

    @Column(name = "verified_at")
    private Instant verifiedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ProviderProfile() {
    }

    public ProviderProfile(
            User user,
            ProviderType providerType,
            String displayName,
            String contactPersonName,
            String contactEmail,
            String contactPhone,
            String addressLine,
            String city,
            String district,
            String postalCode,
            String description,
            String nicNumber
    ) {
        this.user = user;
        this.providerType = providerType;
        this.displayName = displayName;
        this.contactPersonName = contactPersonName;
        this.contactEmail = contactEmail;
        this.contactPhone = contactPhone;
        this.addressLine = addressLine;
        this.city = city;
        this.district = district;
        this.postalCode = postalCode;
        this.description = description;
        this.nicNumber = nicNumber;
        this.verificationStatus = providerType.initialVerificationStatus();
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
        if (this.verificationStatus == null && this.providerType != null) {
            this.verificationStatus = this.providerType.initialVerificationStatus();
        }
    }

    @PreUpdate
    void preUpdate() {
        this.updatedAt = Instant.now();
    }

    public void updateDetails(
            String displayName,
            String contactPersonName,
            String contactEmail,
            String contactPhone,
            String addressLine,
            String city,
            String district,
            String postalCode,
            String description,
            String nicNumber
    ) {
        this.displayName = displayName;
        this.contactPersonName = contactPersonName;
        this.contactEmail = contactEmail;
        this.contactPhone = contactPhone;
        this.addressLine = addressLine;
        this.city = city;
        this.district = district;
        this.postalCode = postalCode;
        this.description = description;
        this.nicNumber = nicNumber;
    }

    public void approveVerification(User adminActor, String note) {
        this.verificationStatus = VerificationStatus.APPROVED;
        this.verificationNote = note;
        this.verifiedByUser = adminActor;
        this.verifiedAt = Instant.now();
    }

    public void rejectVerification(User adminActor, String reason) {
        this.verificationStatus = VerificationStatus.REJECTED;
        this.verificationNote = reason;
        this.verifiedByUser = adminActor;
        this.verifiedAt = Instant.now();
    }

    public boolean isEligibleToPublishListings() {
        return providerType.isRentalListingCapable()
                && (!providerType.requiresAdminReview() || verificationStatus == VerificationStatus.APPROVED);
    }

    public UUID getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public ProviderType getProviderType() {
        return providerType;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getContactPersonName() {
        return contactPersonName;
    }

    public String getContactEmail() {
        return contactEmail;
    }

    public String getContactPhone() {
        return contactPhone;
    }

    public String getAddressLine() {
        return addressLine;
    }

    public String getCity() {
        return city;
    }

    public String getDistrict() {
        return district;
    }

    public String getPostalCode() {
        return postalCode;
    }

    public String getDescription() {
        return description;
    }

    public String getNicNumber() {
        return nicNumber;
    }

    public VerificationStatus getVerificationStatus() {
        return verificationStatus;
    }

    public String getVerificationNote() {
        return verificationNote;
    }

    public User getVerifiedByUser() {
        return verifiedByUser;
    }

    public Instant getVerifiedAt() {
        return verifiedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
