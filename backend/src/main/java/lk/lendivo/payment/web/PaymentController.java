package lk.lendivo.payment.web;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lk.lendivo.identity.security.AuthenticatedUserPrincipal;
import lk.lendivo.payment.service.PaymentWorkflowService;
import lk.lendivo.payment.web.dto.ConfirmPhysicalPaymentRequest;
import lk.lendivo.payment.web.dto.InitiatePaymentRequest;
import lk.lendivo.payment.web.dto.InitiatePaymentResponse;
import lk.lendivo.payment.web.dto.PayHereNotifyAckResponse;
import lk.lendivo.payment.web.dto.PaymentTransactionResponse;
import lk.lendivo.payment.web.dto.ReservationPaymentSummaryResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class PaymentController {

    private final PaymentWorkflowService paymentWorkflowService;

    public PaymentController(PaymentWorkflowService paymentWorkflowService) {
        this.paymentWorkflowService = paymentWorkflowService;
    }

    @PostMapping("/api/payments/initiate")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('CUSTOMER')")
    public InitiatePaymentResponse initiatePayment(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @Valid @RequestBody InitiatePaymentRequest request
    ) {
        return paymentWorkflowService.initiatePayment(principal, request);
    }

    /**
     * PayHere server-to-server notification endpoint (application/x-www-form-urlencoded).
     * Authenticated cryptographically via merchant_id and md5sig verification.
     */
    @PostMapping(
            value = "/api/payments/payhere/notify",
            consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE
    )
    public PayHereNotifyAckResponse handlePayHereNotification(
            @RequestParam(name = "merchant_id", required = false) String merchantId,
            @RequestParam(name = "order_id", required = false) String orderId,
            @RequestParam(name = "payment_id", required = false) String paymentId,
            @RequestParam(name = "payhere_amount", required = false) String payhereAmount,
            @RequestParam(name = "payhere_currency", required = false) String payhereCurrency,
            @RequestParam(name = "status_code", required = false) String statusCode,
            @RequestParam(name = "md5sig", required = false) String md5sig,
            @RequestParam(name = "status_message", required = false) String statusMessage
    ) {
        return paymentWorkflowService.processPayHereNotification(
                merchantId,
                orderId,
                paymentId,
                payhereAmount,
                payhereCurrency,
                statusCode,
                md5sig,
                statusMessage
        );
    }

    @PostMapping("/api/payments/pay-at-shop/confirm")
    @PreAuthorize("hasAnyRole('SHOP_OWNER','INDIVIDUAL_LENDER','ADMIN')")
    public PaymentTransactionResponse confirmPhysicalPayment(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @Valid @RequestBody ConfirmPhysicalPaymentRequest request
    ) {
        return paymentWorkflowService.confirmPhysicalPayment(principal, request);
    }

    @GetMapping("/api/payments/{paymentId}")
    @PreAuthorize("hasAnyRole('CUSTOMER','SHOP_OWNER','INDIVIDUAL_LENDER','ADMIN')")
    public PaymentTransactionResponse getTransaction(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID paymentId
    ) {
        return paymentWorkflowService.getTransaction(principal, paymentId);
    }

    @GetMapping("/api/reservations/{reservationId}/payments")
    @PreAuthorize("hasAnyRole('CUSTOMER','SHOP_OWNER','INDIVIDUAL_LENDER','ADMIN')")
    public ReservationPaymentSummaryResponse getReservationPayments(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID reservationId
    ) {
        return paymentWorkflowService.getReservationPayments(principal, reservationId);
    }

    @GetMapping("/api/payments/customer/history")
    @PreAuthorize("hasRole('CUSTOMER')")
    public List<PaymentTransactionResponse> getCustomerHistory(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal
    ) {
        return paymentWorkflowService.listCustomerHistory(principal);
    }

    @GetMapping("/api/payments/provider/history")
    @PreAuthorize("hasAnyRole('SHOP_OWNER','INDIVIDUAL_LENDER','ADMIN')")
    public List<PaymentTransactionResponse> getProviderHistory(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String paymentMethod
    ) {
        return paymentWorkflowService.listProviderHistory(principal, status, paymentMethod);
    }
}
