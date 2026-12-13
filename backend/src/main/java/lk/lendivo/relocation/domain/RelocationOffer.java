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
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lk.lendivo.identity.domain.User;
import lk.lendivo.shop.domain.Shop;

@Entity
@Table(name = "relocation_offers")
public class RelocationOffer {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "submission_id", nullable = false, updatable = false)
    private RelocationSubmission submission;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_id", nullable = false, updatable = false)
    private Shop shop;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "offered_by_user_id", nullable = false, updatable = false)
    private User offeredByUser;

    @Column(name = "offer_amount", nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal offerAmount;

    @Column(name = "currency", nullable = false, updatable = false, length = 10)
    private String currency = "LKR";

    @Column(name = "offer_notes", updatable = false, length = 1500)
    private String offerNotes;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private RelocationOfferStatus status = RelocationOfferStatus.PENDING;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "responded_by_user_id")
    private User respondedByUser;

    @Column(name = "response_note", length = 1000)
    private String responseNote;

    @Column(name = "responded_at")
    private Instant respondedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected RelocationOffer() {
    }

    public RelocationOffer(
            RelocationSubmission submission,
            Shop shop,
            User offeredByUser,
            BigDecimal offerAmount,
            String currency,
            String offerNotes,
            Instant expiresAt
    ) {
        this.submission = submission;
        this.shop = shop;
        this.offeredByUser = offeredByUser;
        this.offerAmount = offerAmount;
        this.currency = currency;
        this.offerNotes = offerNotes;
        this.expiresAt = expiresAt;
        this.status = RelocationOfferStatus.PENDING;
    }

    @PrePersist
    void prePersist() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
        if (this.status == null) {
            this.status = RelocationOfferStatus.PENDING;
        }
    }

    public boolean isExpiredAt(Instant referenceTime) {
        return this.expiresAt != null && !this.expiresAt.isAfter(referenceTime);
    }

    public void accept(User actor, String note) {
        this.status = RelocationOfferStatus.ACCEPTED;
        this.respondedByUser = actor;
        this.responseNote = note;
        this.respondedAt = Instant.now();
    }

    public void decline(User actor, String note) {
        this.status = RelocationOfferStatus.DECLINED;
        this.respondedByUser = actor;
        this.responseNote = note;
        this.respondedAt = Instant.now();
    }

    public void markExpired() {
        this.status = RelocationOfferStatus.EXPIRED;
        this.respondedAt = Instant.now();
    }

    public void markWithdrawn(User actor, String note) {
        this.status = RelocationOfferStatus.WITHDRAWN;
        this.respondedByUser = actor;
        this.responseNote = note;
        this.respondedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public RelocationSubmission getSubmission() {
        return submission;
    }

    public Shop getShop() {
        return shop;
    }

    public User getOfferedByUser() {
        return offeredByUser;
    }

    public BigDecimal getOfferAmount() {
        return offerAmount;
    }

    public String getCurrency() {
        return currency;
    }

    public String getOfferNotes() {
        return offerNotes;
    }

    public RelocationOfferStatus getStatus() {
        return status;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public User getRespondedByUser() {
        return respondedByUser;
    }

    public String getResponseNote() {
        return responseNote;
    }

    public Instant getRespondedAt() {
        return respondedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
