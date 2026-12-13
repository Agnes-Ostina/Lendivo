package lk.lendivo.payment.web.dto;

import lk.lendivo.payment.domain.CallbackProcessingStatus;
import lk.lendivo.payment.domain.PaymentStatus;

public record PayHereNotifyAckResponse(
        String orderId,
        CallbackProcessingStatus processingStatus,
        PaymentStatus transactionStatus,
        String message
) {
}
