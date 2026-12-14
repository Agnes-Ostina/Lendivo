package lk.lendivo.payment.repository;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lk.lendivo.payment.domain.PaymentMethod;
import lk.lendivo.payment.domain.PaymentPurpose;
import lk.lendivo.payment.domain.PaymentStatus;
import lk.lendivo.payment.domain.PaymentTransaction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentTransactionRepository
        extends JpaRepository<PaymentTransaction, UUID>, JpaSpecificationExecutor<PaymentTransaction> {

    @Override
    @EntityGraph(attributePaths = {
            "reservation",
            "chargeBreakdown",
            "settlement",
            "customer",
            "providerUser",
            "providerProfile"
    })
    Page<PaymentTransaction> findAll(Specification<PaymentTransaction> spec, Pageable pageable);

    @EntityGraph(attributePaths = {
            "reservation",
            "chargeBreakdown",
            "settlement",
            "customer",
            "providerUser",
            "providerProfile"
    })
    Optional<PaymentTransaction> findWithDetailsById(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM PaymentTransaction t WHERE t.id = :id")
    Optional<PaymentTransaction> findByIdForUpdate(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM PaymentTransaction t WHERE t.internalReference = :internalReference")
    Optional<PaymentTransaction> findByInternalReferenceForUpdate(@Param("internalReference") String internalReference);

    Optional<PaymentTransaction> findByInternalReference(String internalReference);

    boolean existsByReservationIdAndPaymentPurposeAndStatus(
            UUID reservationId,
            PaymentPurpose paymentPurpose,
            PaymentStatus status
    );

    List<PaymentTransaction> findAllByReservationIdAndPaymentPurposeAndStatusOrderByCreatedAtDesc(
            UUID reservationId,
            PaymentPurpose paymentPurpose,
            PaymentStatus status
    );

    @EntityGraph(attributePaths = {
            "reservation",
            "chargeBreakdown",
            "settlement",
            "customer",
            "providerUser",
            "providerProfile"
    })
    List<PaymentTransaction> findAllByReservationIdOrderByCreatedAtDesc(UUID reservationId);

    @EntityGraph(attributePaths = {
            "reservation",
            "chargeBreakdown",
            "settlement",
            "customer",
            "providerUser",
            "providerProfile"
    })
    List<PaymentTransaction> findAllByCustomerIdOrderByCreatedAtDesc(UUID customerId);

    @EntityGraph(attributePaths = {
            "reservation",
            "chargeBreakdown",
            "settlement",
            "customer",
            "providerUser",
            "providerProfile"
    })
    List<PaymentTransaction> findAllByProviderUserIdOrderByCreatedAtDesc(UUID providerUserId);

    @EntityGraph(attributePaths = {
            "reservation",
            "chargeBreakdown",
            "settlement",
            "customer",
            "providerUser",
            "providerProfile"
    })
    List<PaymentTransaction> findAllByOrderByCreatedAtDesc();

    @EntityGraph(attributePaths = {
            "reservation",
            "chargeBreakdown",
            "settlement",
            "customer",
            "providerUser",
            "providerProfile"
    })
    List<PaymentTransaction> findAllByProviderUserIdAndPaymentMethodAndStatusOrderByCreatedAtDesc(
            UUID providerUserId,
            PaymentMethod paymentMethod,
            PaymentStatus status
    );

    long countByStatus(PaymentStatus status);

    long countByCustomerId(UUID customerId);
}
