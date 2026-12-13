package lk.lendivo.payment.web.dto;

import java.time.Instant;
import java.util.UUID;
import lk.lendivo.payment.domain.PaymentAttempt;
import lk.lendivo.payment.domain.PaymentAttemptStatus;

public record PaymentAttemptResponse(
        UUID id,
        int attemptNumber,
        String gatewayReference,
        PaymentAttemptStatus attemptStatus,
        String gatewayStatusCode,
        String safeGatewayMessage,
        Instant initiatedAt,
        Instant completedAt
) {
    public static PaymentAttemptResponse from(PaymentAttempt attempt) {
        return new PaymentAttemptResponse(
                attempt.getId(),
                attempt.getAttemptNumber(),
                attempt.getGatewayReference(),
                attempt.getAttemptStatus(),
                attempt.getGatewayStatusCode(),
                attempt.getSafeGatewayMessage(),
                attempt.getInitiatedAt(),
                attempt.getCompletedAt()
        );
    }
}
