package lk.lendivo.payment.domain;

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
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payment_attempts")
public class PaymentAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "transaction_id", nullable = false, updatable = false)
    private PaymentTransaction transaction;

    @Column(name = "attempt_number", nullable = false, updatable = false)
    private int attemptNumber;

    @Column(name = "gateway_reference", length = 120)
    private String gatewayReference;

    @Enumerated(EnumType.STRING)
    @Column(name = "attempt_status", nullable = false, length = 30)
    private PaymentAttemptStatus attemptStatus = PaymentAttemptStatus.INITIATED;

    @Column(name = "gateway_status_code", length = 20)
    private String gatewayStatusCode;

    @Column(name = "safe_gateway_message", length = 500)
    private String safeGatewayMessage;

    @Column(name = "initiated_at", nullable = false, updatable = false)
    private Instant initiatedAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    protected PaymentAttempt() {
    }

    public PaymentAttempt(PaymentTransaction transaction, int attemptNumber, String safeGatewayMessage) {
        this.transaction = transaction;
        this.attemptNumber = attemptNumber;
        this.attemptStatus = PaymentAttemptStatus.INITIATED;
        this.safeGatewayMessage = safeGatewayMessage;
    }

    @PrePersist
    void prePersist() {
        if (this.initiatedAt == null) {
            this.initiatedAt = Instant.now();
        }
        if (this.attemptStatus == null) {
            this.attemptStatus = PaymentAttemptStatus.INITIATED;
        }
    }

    public void updateOutcome(
            PaymentAttemptStatus status,
            String gatewayReference,
            String gatewayStatusCode,
            String safeGatewayMessage,
            boolean completed
    ) {
        this.attemptStatus = status;
        if (gatewayReference != null && !gatewayReference.isBlank()) {
            this.gatewayReference = gatewayReference.trim();
        }
        if (gatewayStatusCode != null && !gatewayStatusCode.isBlank()) {
            this.gatewayStatusCode = gatewayStatusCode.trim();
        }
        if (safeGatewayMessage != null && !safeGatewayMessage.isBlank()) {
            this.safeGatewayMessage = safeGatewayMessage;
        }
        if (completed && this.completedAt == null) {
            this.completedAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public PaymentTransaction getTransaction() {
        return transaction;
    }

    public int getAttemptNumber() {
        return attemptNumber;
    }

    public String getGatewayReference() {
        return gatewayReference;
    }

    public PaymentAttemptStatus getAttemptStatus() {
        return attemptStatus;
    }

    public String getGatewayStatusCode() {
        return gatewayStatusCode;
    }

    public String getSafeGatewayMessage() {
        return safeGatewayMessage;
    }

    public Instant getInitiatedAt() {
        return initiatedAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }
}
