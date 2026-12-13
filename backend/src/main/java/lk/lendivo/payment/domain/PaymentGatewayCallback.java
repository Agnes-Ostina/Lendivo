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
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payment_gateway_callbacks")
public class PaymentGatewayCallback {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "transaction_id")
    private PaymentTransaction transaction;

    @Enumerated(EnumType.STRING)
    @Column(name = "gateway_name", nullable = false, updatable = false, length = 30)
    private PaymentGatewayName gatewayName = PaymentGatewayName.PAYHERE_SANDBOX;

    @Column(name = "gateway_event_reference", updatable = false, length = 120)
    private String gatewayEventReference;

    @Column(name = "order_reference", updatable = false, length = 60)
    private String orderReference;

    @Column(name = "payload_fingerprint", nullable = false, updatable = false, length = 64)
    private String payloadFingerprint;

    @Column(name = "gateway_status_code", updatable = false, length = 20)
    private String gatewayStatusCode;

    @Column(name = "reported_amount", updatable = false, precision = 12, scale = 2)
    private BigDecimal reportedAmount;

    @Column(name = "reported_currency", updatable = false, length = 10)
    private String reportedCurrency;

    @Column(name = "signature_valid", nullable = false, updatable = false)
    private boolean signatureValid;

    @Enumerated(EnumType.STRING)
    @Column(name = "processing_status", nullable = false, updatable = false, length = 40)
    private CallbackProcessingStatus processingStatus;

    @Column(name = "processing_result", nullable = false, updatable = false, length = 500)
    private String processingResult;

    @Column(name = "received_at", nullable = false, updatable = false)
    private Instant receivedAt;

    protected PaymentGatewayCallback() {
    }

    public PaymentGatewayCallback(
            PaymentTransaction transaction,
            PaymentGatewayName gatewayName,
            String gatewayEventReference,
            String orderReference,
            String payloadFingerprint,
            String gatewayStatusCode,
            BigDecimal reportedAmount,
            String reportedCurrency,
            boolean signatureValid,
            CallbackProcessingStatus processingStatus,
            String processingResult
    ) {
        this.transaction = transaction;
        this.gatewayName = gatewayName;
        this.gatewayEventReference = gatewayEventReference;
        this.orderReference = orderReference;
        this.payloadFingerprint = payloadFingerprint;
        this.gatewayStatusCode = gatewayStatusCode;
        this.reportedAmount = reportedAmount;
        this.reportedCurrency = reportedCurrency;
        this.signatureValid = signatureValid;
        this.processingStatus = processingStatus;
        this.processingResult = processingResult;
    }

    @PrePersist
    void prePersist() {
        if (this.receivedAt == null) {
            this.receivedAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public PaymentTransaction getTransaction() {
        return transaction;
    }

    public PaymentGatewayName getGatewayName() {
        return gatewayName;
    }

    public String getGatewayEventReference() {
        return gatewayEventReference;
    }

    public String getOrderReference() {
        return orderReference;
    }

    public String getPayloadFingerprint() {
        return payloadFingerprint;
    }

    public String getGatewayStatusCode() {
        return gatewayStatusCode;
    }

    public BigDecimal getReportedAmount() {
        return reportedAmount;
    }

    public String getReportedCurrency() {
        return reportedCurrency;
    }

    public boolean isSignatureValid() {
        return signatureValid;
    }

    public CallbackProcessingStatus getProcessingStatus() {
        return processingStatus;
    }

    public String getProcessingResult() {
        return processingResult;
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }
}
