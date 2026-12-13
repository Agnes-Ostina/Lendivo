package lk.lendivo.payment.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lk.lendivo.payment.domain.PhysicalPaymentConfirmation;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PhysicalPaymentConfirmationRepository extends JpaRepository<PhysicalPaymentConfirmation, UUID> {

    @EntityGraph(attributePaths = {"confirmedByUser"})
    Optional<PhysicalPaymentConfirmation> findByTransactionId(UUID transactionId);

    @EntityGraph(attributePaths = {"confirmedByUser"})
    List<PhysicalPaymentConfirmation> findAllByTransactionIdIn(List<UUID> transactionIds);
}
