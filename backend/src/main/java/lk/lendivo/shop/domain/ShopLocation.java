package lk.lendivo.shop.domain;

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

@Entity
@Table(name = "shop_locations")
public class ShopLocation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_id", nullable = false, updatable = false)
    private Shop shop;

    @Column(name = "location_name", nullable = false, length = 150)
    private String locationName;

    @Column(name = "address_line", nullable = false, length = 255)
    private String addressLine;

    @Column(name = "city", nullable = false, length = 100)
    private String city;

    @Column(name = "district", nullable = false, length = 100)
    private String district;

    @Column(name = "latitude", precision = 9, scale = 6)
    private BigDecimal latitude;

    @Column(name = "longitude", precision = 9, scale = 6)
    private BigDecimal longitude;

    @Column(name = "contact_phone", length = 30)
    private String contactPhone;

    @Column(name = "operating_hours", nullable = false, length = 255)
    private String operatingHours;

    @Column(name = "is_primary", nullable = false)
    private boolean primaryLocation;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ShopStatus status = ShopStatus.ACTIVE;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ShopLocation() {
    }

    public ShopLocation(
            Shop shop,
            String locationName,
            String addressLine,
            String city,
            String district,
            BigDecimal latitude,
            BigDecimal longitude,
            String contactPhone,
            String operatingHours,
            boolean primaryLocation
    ) {
        this.shop = shop;
        this.locationName = locationName;
        this.addressLine = addressLine;
        this.city = city;
        this.district = district;
        this.latitude = latitude;
        this.longitude = longitude;
        this.contactPhone = contactPhone;
        this.operatingHours = operatingHours;
        this.primaryLocation = primaryLocation;
        this.status = ShopStatus.ACTIVE;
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
            this.status = ShopStatus.ACTIVE;
        }
    }

    @PreUpdate
    void preUpdate() {
        this.updatedAt = Instant.now();
    }

    public void updateDetails(
            String locationName,
            String addressLine,
            String city,
            String district,
            BigDecimal latitude,
            BigDecimal longitude,
            String contactPhone,
            String operatingHours,
            boolean primaryLocation
    ) {
        this.locationName = locationName;
        this.addressLine = addressLine;
        this.city = city;
        this.district = district;
        this.latitude = latitude;
        this.longitude = longitude;
        this.contactPhone = contactPhone;
        this.operatingHours = operatingHours;
        this.primaryLocation = primaryLocation;
    }

    public void clearPrimary() {
        this.primaryLocation = false;
    }

    public void deactivate() {
        this.status = ShopStatus.INACTIVE;
        this.primaryLocation = false;
    }

    public boolean isActive() {
        return this.status == ShopStatus.ACTIVE;
    }

    public UUID getId() {
        return id;
    }

    public Shop getShop() {
        return shop;
    }

    public String getLocationName() {
        return locationName;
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

    public BigDecimal getLatitude() {
        return latitude;
    }

    public BigDecimal getLongitude() {
        return longitude;
    }

    public String getContactPhone() {
        return contactPhone;
    }

    public String getOperatingHours() {
        return operatingHours;
    }

    public boolean isPrimaryLocation() {
        return primaryLocation;
    }

    public ShopStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
