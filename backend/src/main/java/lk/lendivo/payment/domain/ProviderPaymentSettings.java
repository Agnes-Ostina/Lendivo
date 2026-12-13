package lk.lendivo.payment.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
import java.time.Instant;
import java.util.UUID;
import lk.lendivo.identity.domain.User;
import lk.lendivo.provider.domain.ProviderProfile;

@Entity
@Table(name = "provider_payment_settings")
public class ProviderPaymentSettings {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "provider_profile_id", nullable = false, updatable = false, unique = true)
    private ProviderProfile providerProfile;

    @Column(name = "online_payment_enabled", nullable = false)
    private boolean onlinePaymentEnabled = true;

    @Column(name = "pay_at_shop_enabled", nullable = false)
    private boolean payAtShopEnabled = false;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by_user_id")
    private User updatedByUser;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ProviderPaymentSettings() {
    }

    public ProviderPaymentSettings(
            ProviderProfile providerProfile,
            boolean onlinePaymentEnabled,
            boolean payAtShopEnabled,
            User updatedByUser
    ) {
        this.providerProfile = providerProfile;
        this.onlinePaymentEnabled = onlinePaymentEnabled;
        this.payAtShopEnabled = payAtShopEnabled;
        this.updatedByUser = updatedByUser;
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
    }

    @PreUpdate
    void preUpdate() {
        this.updatedAt = Instant.now();
    }

    public void updateSettings(boolean onlinePaymentEnabled, boolean payAtShopEnabled, User updatedByUser) {
        this.onlinePaymentEnabled = onlinePaymentEnabled;
        this.payAtShopEnabled = payAtShopEnabled;
        this.updatedByUser = updatedByUser;
    }

    public UUID getId() {
        return id;
    }

    public ProviderProfile getProviderProfile() {
        return providerProfile;
    }

    public boolean isOnlinePaymentEnabled() {
        return onlinePaymentEnabled;
    }

    public boolean isPayAtShopEnabled() {
        return payAtShopEnabled;
    }

    public User getUpdatedByUser() {
        return updatedByUser;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
