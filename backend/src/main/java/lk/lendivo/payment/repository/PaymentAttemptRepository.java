package lk.lendivo.payment.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lk.lendivo.payment.domain.PaymentAttempt;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentAttemptRepository extends JpaRepository<PaymentAttempt, UUID> {

    List<PaymentAttempt> findAllByTransactionIdOrderByAttemptNumberAsc(UUID transactionId);

    List<PaymentAttempt> findAllByTransactionIdInOrderByTransactionIdAscAttemptNumberAsc(List<UUID> transactionIds);

    Optional<PaymentAttempt> findTopByTransactionIdOrderByAttemptNumberDesc(UUID transactionId);
}
