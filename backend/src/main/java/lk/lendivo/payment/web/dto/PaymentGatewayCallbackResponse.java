package lk.lendivo.payment.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lk.lendivo.payment.domain.CallbackProcessingStatus;
import lk.lendivo.payment.domain.PaymentGatewayCallback;

public record PaymentGatewayCallbackResponse(
        UUID id,
        String gatewayEventReference,
        String gatewayStatusCode,
        BigDecimal reportedAmount,
        String reportedCurrency,
        boolean signatureValid,
        CallbackProcessingStatus processingStatus,
        String processingResult,
        Instant receivedAt
) {
    public static PaymentGatewayCallbackResponse from(PaymentGatewayCallback callback) {
        return new PaymentGatewayCallbackResponse(
                callback.getId(),
                callback.getGatewayEventReference(),
                callback.getGatewayStatusCode(),
                callback.getReportedAmount(),
                callback.getReportedCurrency(),
                callback.isSignatureValid(),
                callback.getProcessingStatus(),
                callback.getProcessingResult(),
                callback.getReceivedAt()
        );
    }
}
