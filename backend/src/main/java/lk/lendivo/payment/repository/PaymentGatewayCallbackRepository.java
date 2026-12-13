package lk.lendivo.payment.repository;

import java.util.List;
import java.util.UUID;
import lk.lendivo.payment.domain.CallbackProcessingStatus;
import lk.lendivo.payment.domain.PaymentGatewayCallback;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentGatewayCallbackRepository extends JpaRepository<PaymentGatewayCallback, UUID> {

    boolean existsByTransactionIdAndPayloadFingerprintAndProcessingStatus(
            UUID transactionId,
            String payloadFingerprint,
            CallbackProcessingStatus processingStatus
    );

    List<PaymentGatewayCallback> findAllByTransactionIdOrderByReceivedAtDesc(UUID transactionId);
}
