package lk.lendivo.payment.service;

import java.math.BigDecimal;
import java.util.UUID;
import lk.lendivo.payment.domain.CallbackProcessingStatus;
import lk.lendivo.payment.domain.PaymentGatewayCallback;
import lk.lendivo.payment.domain.PaymentGatewayName;
import lk.lendivo.payment.domain.PaymentTransaction;
import lk.lendivo.payment.repository.PaymentGatewayCallbackRepository;
import lk.lendivo.payment.repository.PaymentTransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Persists callback audit records in an independent transaction so even rejected callbacks
 * (invalid signature, merchant mismatch, amount mismatch, etc.) remain durably recorded.
 */
@Service
public class PaymentCallbackAuditService {

    private final PaymentGatewayCallbackRepository callbackRepository;
    private final PaymentTransactionRepository transactionRepository;

    public PaymentCallbackAuditService(
            PaymentGatewayCallbackRepository callbackRepository,
            PaymentTransactionRepository transactionRepository
    ) {
        this.callbackRepository = callbackRepository;
        this.transactionRepository = transactionRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public PaymentGatewayCallback recordAuditedCallback(
            UUID transactionId,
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
        PaymentTransaction txRef = transactionId != null
                ? transactionRepository.getReferenceById(transactionId)
                : null;
        PaymentGatewayCallback callback = new PaymentGatewayCallback(
                txRef,
                gatewayName,
                normalizeOptional(gatewayEventReference, 120),
                normalizeOptional(orderReference, 60),
                payloadFingerprint,
                normalizeOptional(gatewayStatusCode, 20),
                reportedAmount,
                normalizeOptional(reportedCurrency, 10),
                signatureValid,
                processingStatus,
                truncate(processingResult, 500)
        );
        return callbackRepository.saveAndFlush(callback);
    }

    private static String normalizeOptional(String value, int maxLen) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.length() > maxLen ? trimmed.substring(0, maxLen) : trimmed;
    }

    private static String truncate(String value, int maxLen) {
        if (value == null || value.isBlank()) {
            return "Callback processed.";
        }
        String trimmed = value.trim();
        return trimmed.length() > maxLen ? trimmed.substring(0, maxLen) : trimmed;
    }
}
