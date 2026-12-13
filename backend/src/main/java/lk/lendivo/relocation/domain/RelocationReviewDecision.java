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
@Table(name = "relocation_review_decisions")
public class RelocationReviewDecision {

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

    @Enumerated(EnumType.STRING)
    @Column(name = "decision_type", nullable = false, updatable = false, length = 30)
    private RelocationDecisionType decisionType;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "decided_by_user_id", nullable = false, updatable = false)
    private User decidedByUser;

    @Column(name = "reason", updatable = false, length = 1500)
    private String reason;

    @Column(name = "offer_amount", updatable = false, precision = 12, scale = 2)
    private BigDecimal offerAmount;

    @Column(name = "decided_at", nullable = false, updatable = false)
    private Instant decidedAt;

    protected RelocationReviewDecision() {
    }

    public RelocationReviewDecision(
            RelocationSubmission submission,
            Shop shop,
            RelocationDecisionType decisionType,
            User decidedByUser,
            String reason,
            BigDecimal offerAmount
    ) {
        this.submission = submission;
        this.shop = shop;
        this.decisionType = decisionType;
        this.decidedByUser = decidedByUser;
        this.reason = reason;
        this.offerAmount = offerAmount;
    }

    @PrePersist
    void prePersist() {
        if (this.decidedAt == null) {
            this.decidedAt = Instant.now();
        }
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

    public RelocationDecisionType getDecisionType() {
        return decisionType;
    }

    public User getDecidedByUser() {
        return decidedByUser;
    }

    public String getReason() {
        return reason;
    }

    public BigDecimal getOfferAmount() {
        return offerAmount;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }
}
