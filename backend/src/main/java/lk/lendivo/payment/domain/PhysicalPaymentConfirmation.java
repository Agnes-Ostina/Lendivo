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
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lk.lendivo.identity.domain.User;
import lk.lendivo.reservation.domain.Reservation;

@Entity
@Table(name = "physical_payment_confirmations")
public class PhysicalPaymentConfirmation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "transaction_id", nullable = false, updatable = false, unique = true)
    private PaymentTransaction transaction;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reservation_id", nullable = false, updatable = false)
    private Reservation reservation;

    @Enumerated(EnumType.STRING)
    @Column(name = "payment_purpose", nullable = false, updatable = false, length = 30)
    private PaymentPurpose paymentPurpose;

    @Column(name = "confirmed_amount", nullable = false, updatable = false, precision = 12, scale = 2)
    private BigDecimal confirmedAmount;

    @Column(name = "currency", nullable = false, updatable = false, length = 10)
    private String currency;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "confirmed_by_user_id", nullable = false, updatable = false)
    private User confirmedByUser;

    @Column(name = "receipt_reference", updatable = false, length = 100)
    private String receiptReference;

    @Column(name = "notes", updatable = false, length = 500)
    private String notes;

    @Column(name = "confirmed_at", nullable = false, updatable = false)
    private Instant confirmedAt;

    protected PhysicalPaymentConfirmation() {
    }

    public PhysicalPaymentConfirmation(
            PaymentTransaction transaction,
            Reservation reservation,
            PaymentPurpose paymentPurpose,
            BigDecimal confirmedAmount,
            String currency,
            User confirmedByUser,
            String receiptReference,
            String notes
    ) {
        this.transaction = transaction;
        this.reservation = reservation;
        this.paymentPurpose = paymentPurpose;
        this.confirmedAmount = confirmedAmount;
        this.currency = currency;
        this.confirmedByUser = confirmedByUser;
        this.receiptReference = receiptReference;
        this.notes = notes;
    }

    @PrePersist
    void prePersist() {
        if (this.confirmedAt == null) {
            this.confirmedAt = Instant.now();
        }
    }

    public UUID getId() {
        return id;
    }

    public PaymentTransaction getTransaction() {
        return transaction;
    }

    public Reservation getReservation() {
        return reservation;
    }

    public PaymentPurpose getPaymentPurpose() {
        return paymentPurpose;
    }

    public BigDecimal getConfirmedAmount() {
        return confirmedAmount;
    }

    public String getCurrency() {
        return currency;
    }

    public User getConfirmedByUser() {
        return confirmedByUser;
    }

    public String getReceiptReference() {
        return receiptReference;
    }

    public String getNotes() {
        return notes;
    }

    public Instant getConfirmedAt() {
        return confirmedAt;
    }
}
