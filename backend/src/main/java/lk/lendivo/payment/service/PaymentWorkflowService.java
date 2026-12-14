package lk.lendivo.payment.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import lk.lendivo.identity.domain.RoleCode;
import lk.lendivo.identity.domain.User;
import lk.lendivo.identity.repository.UserRepository;
import lk.lendivo.identity.security.AuthenticatedUserPrincipal;
import lk.lendivo.notification.service.WorkflowNotificationPublisher;
import lk.lendivo.payment.config.PaymentProperties;
import lk.lendivo.payment.domain.CallbackProcessingStatus;
import lk.lendivo.payment.domain.PaymentAttempt;
import lk.lendivo.payment.domain.PaymentAttemptStatus;
import lk.lendivo.payment.domain.PaymentGatewayCallback;
import lk.lendivo.payment.domain.PaymentGatewayName;
import lk.lendivo.payment.domain.PaymentMethod;
import lk.lendivo.payment.domain.PaymentPurpose;
import lk.lendivo.payment.domain.PaymentStatus;
import lk.lendivo.payment.domain.PaymentTransaction;
import lk.lendivo.payment.domain.PhysicalPaymentConfirmation;
import lk.lendivo.payment.exception.PaymentAccessDeniedException;
import lk.lendivo.payment.exception.PaymentCallbackRejectedException;
import lk.lendivo.payment.exception.PaymentConflictException;
import lk.lendivo.payment.exception.PaymentNotFoundException;
import lk.lendivo.payment.exception.PaymentValidationException;
import lk.lendivo.payment.gateway.PayHereGatewayService;
import lk.lendivo.payment.repository.PaymentAttemptRepository;
import lk.lendivo.payment.repository.PaymentGatewayCallbackRepository;
import lk.lendivo.payment.repository.PaymentTransactionRepository;
import lk.lendivo.payment.repository.PhysicalPaymentConfirmationRepository;
import lk.lendivo.payment.web.dto.ConfirmPhysicalPaymentRequest;
import lk.lendivo.payment.web.dto.InitiatePaymentRequest;
import lk.lendivo.payment.web.dto.InitiatePaymentResponse;
import lk.lendivo.payment.web.dto.PayHereCheckoutDataResponse;
import lk.lendivo.payment.web.dto.PayHereNotifyAckResponse;
import lk.lendivo.payment.web.dto.PaymentAttemptResponse;
import lk.lendivo.payment.web.dto.PaymentGatewayCallbackResponse;
import lk.lendivo.payment.web.dto.PaymentTransactionResponse;
import lk.lendivo.payment.web.dto.PhysicalPaymentConfirmationResponse;
import lk.lendivo.payment.web.dto.ReservationPaymentSummaryResponse;
import lk.lendivo.pricing.domain.RentalSettlement;
import lk.lendivo.pricing.domain.ReservationChargeBreakdown;
import lk.lendivo.pricing.repository.RentalSettlementRepository;
import lk.lendivo.pricing.repository.ReservationChargeBreakdownRepository;
import lk.lendivo.reservation.domain.Reservation;
import lk.lendivo.reservation.domain.ReservationItem;
import lk.lendivo.reservation.domain.ReservationStatus;
import lk.lendivo.reservation.domain.ReservationStatusHistory;
import lk.lendivo.reservation.exception.ReservationNotFoundException;
import lk.lendivo.reservation.repository.ReservationItemRepository;
import lk.lendivo.reservation.repository.ReservationRepository;
import lk.lendivo.reservation.repository.ReservationStatusHistoryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentWorkflowService {

    private static final Logger log = LoggerFactory.getLogger(PaymentWorkflowService.class);
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
    private static final DateTimeFormatter REF_DATE_FORMAT = DateTimeFormatter.BASIC_ISO_DATE;

    private final PaymentTransactionRepository transactionRepository;
    private final PaymentAttemptRepository attemptRepository;
    private final PaymentGatewayCallbackRepository callbackRepository;
    private final PhysicalPaymentConfirmationRepository physicalConfirmationRepository;
    private final ReservationRepository reservationRepository;
    private final ReservationItemRepository reservationItemRepository;
    private final ReservationStatusHistoryRepository statusHistoryRepository;
    private final ReservationChargeBreakdownRepository breakdownRepository;
    private final RentalSettlementRepository settlementRepository;
    private final UserRepository userRepository;
    private final ProviderPaymentSettingsService paymentSettingsService;
    private final PayHereGatewayService payHereGatewayService;
    private final PaymentCallbackAuditService callbackAuditService;
    private final PaymentProperties paymentProperties;
    private final WorkflowNotificationPublisher notificationPublisher;

    public PaymentWorkflowService(
            PaymentTransactionRepository transactionRepository,
            PaymentAttemptRepository attemptRepository,
            PaymentGatewayCallbackRepository callbackRepository,
            PhysicalPaymentConfirmationRepository physicalConfirmationRepository,
            ReservationRepository reservationRepository,
            ReservationItemRepository reservationItemRepository,
            ReservationStatusHistoryRepository statusHistoryRepository,
            ReservationChargeBreakdownRepository breakdownRepository,
            RentalSettlementRepository settlementRepository,
            UserRepository userRepository,
            ProviderPaymentSettingsService paymentSettingsService,
            PayHereGatewayService payHereGatewayService,
            PaymentCallbackAuditService callbackAuditService,
            PaymentProperties paymentProperties,
            WorkflowNotificationPublisher notificationPublisher
    ) {
        this.transactionRepository = transactionRepository;
        this.attemptRepository = attemptRepository;
        this.callbackRepository = callbackRepository;
        this.physicalConfirmationRepository = physicalConfirmationRepository;
        this.reservationRepository = reservationRepository;
        this.reservationItemRepository = reservationItemRepository;
        this.statusHistoryRepository = statusHistoryRepository;
        this.breakdownRepository = breakdownRepository;
        this.settlementRepository = settlementRepository;
        this.userRepository = userRepository;
        this.paymentSettingsService = paymentSettingsService;
        this.payHereGatewayService = payHereGatewayService;
        this.callbackAuditService = callbackAuditService;
        this.paymentProperties = paymentProperties;
        this.notificationPublisher = notificationPublisher;
    }

    @Transactional
    public InitiatePaymentResponse initiatePayment(
            AuthenticatedUserPrincipal principal,
            InitiatePaymentRequest request
    ) {
        User customer = requireActiveUser(principal.userId());

        // Lock reservation row to prevent concurrent duplicate payment initiations for the same stage
        Reservation locked = reservationRepository.findByIdForUpdate(request.reservationId())
                .orElseThrow(ReservationNotFoundException::new);
        Reservation reservation = reservationRepository.findWithDetailsById(locked.getId())
                .orElseThrow(ReservationNotFoundException::new);

        if (!reservation.getCustomer().getId().equals(customer.getId())) {
            throw new PaymentAccessDeniedException(
                    "You can only initiate payments for your own reservations.");
        }

        String configuredCurrency = configuredCurrency();
        if (request.currency() != null && !request.currency().isBlank()
                && !request.currency().trim().equalsIgnoreCase(configuredCurrency)) {
            throw new PaymentValidationException(
                    "Unsupported payment currency.",
                    Map.of("currency", "Payments must use " + configuredCurrency + ".")
            );
        }

        ProviderPaymentSettingsService.EffectivePaymentMethods methods =
                paymentSettingsService.getEffectiveMethodsForProfile(reservation.getProviderProfile().getId());
        if (request.paymentMethod() == PaymentMethod.PAYHERE_ONLINE && !methods.onlinePaymentEnabled()) {
            throw new PaymentValidationException(
                    "Online payment is not enabled by this provider.",
                    Map.of("paymentMethod", "This provider does not currently accept online payments.")
            );
        }
        if (request.paymentMethod() == PaymentMethod.PAY_AT_SHOP && !methods.payAtShopEnabled()) {
            throw new PaymentValidationException(
                    "Pay-at-shop is not enabled by this provider.",
                    Map.of("paymentMethod", "This provider requires online payment; pay-at-shop is disabled.")
            );
        }

        AuthoritativeCharge charge = resolveAuthoritativeCharge(reservation, request.paymentPurpose());

        if (request.expectedAmount() != null) {
            BigDecimal supplied = request.expectedAmount().setScale(2, RoundingMode.HALF_UP);
            if (supplied.compareTo(charge.amount()) != 0) {
                throw new PaymentValidationException(
                        "Supplied payment amount does not match the authoritative reservation charge.",
                        Map.of("expectedAmount", "Expected authoritative amount is " + charge.amount() + " " + configuredCurrency + ".")
                );
            }
        }

        if (transactionRepository.existsByReservationIdAndPaymentPurposeAndStatus(
                reservation.getId(), request.paymentPurpose(), PaymentStatus.SUCCEEDED)) {
            throw new PaymentConflictException(
                    "Payment for " + formatPurposeLabel(request.paymentPurpose()) + " has already been completed.");
        }

        // Handle existing PENDING transactions for the same stage idempotently
        List<PaymentTransaction> pendingTransactions = transactionRepository
                .findAllByReservationIdAndPaymentPurposeAndStatusOrderByCreatedAtDesc(
                        reservation.getId(),
                        request.paymentPurpose(),
                        PaymentStatus.PENDING
                );

        PaymentTransaction transaction = null;
        for (PaymentTransaction existingPending : pendingTransactions) {
            if (existingPending.getPaymentMethod() == request.paymentMethod()
                    && existingPending.getAmount().compareTo(charge.amount()) == 0) {
                transaction = existingPending;
            } else {
                // Cancel superseded pending transaction (different method or updated draft settlement amount)
                existingPending.markCancelled(null, "Superseded by a newer payment initiation.");
                transactionRepository.saveAndFlush(existingPending);
                attemptRepository.findTopByTransactionIdOrderByAttemptNumberDesc(existingPending.getId())
                        .ifPresent(att -> {
                            att.updateOutcome(
                                    PaymentAttemptStatus.CANCELLED,
                                    null,
                                    null,
                                    "Superseded by a newer payment initiation.",
                                    true
                            );
                            attemptRepository.saveAndFlush(att);
                        });
            }
        }

        if (transaction == null) {
            PaymentGatewayName gatewayName = request.paymentMethod() == PaymentMethod.PAYHERE_ONLINE
                    ? PaymentGatewayName.PAYHERE_SANDBOX
                    : PaymentGatewayName.PHYSICAL_SHOP;
            transaction = transactionRepository.saveAndFlush(new PaymentTransaction(
                    reservation,
                    charge.breakdown(),
                    charge.settlement(),
                    customer,
                    reservation.getProviderUser(),
                    reservation.getProviderProfile(),
                    request.paymentMethod(),
                    request.paymentPurpose(),
                    charge.amount(),
                    configuredCurrency,
                    generateInternalReference(),
                    gatewayName
            ));

            attemptRepository.saveAndFlush(new PaymentAttempt(
                    transaction,
                    1,
                    request.paymentMethod() == PaymentMethod.PAYHERE_ONLINE
                            ? "PayHere Sandbox checkout initiated."
                            : "Pay-at-shop payment selected; awaiting provider confirmation."
            ));

            if (request.paymentMethod() == PaymentMethod.PAY_AT_SHOP) {
                notificationPublisher.notifyPaymentPending(
                        transaction,
                        "Present payment in person at the provider shop to complete confirmation."
                );
            }
        } else if (request.paymentMethod() == PaymentMethod.PAYHERE_ONLINE) {
            // Re-initiating an unpaid pending PayHere checkout creates a new auditable attempt
            int nextAttemptNumber = attemptRepository
                    .findTopByTransactionIdOrderByAttemptNumberDesc(transaction.getId())
                    .map(a -> a.getAttemptNumber() + 1)
                    .orElse(1);
            attemptRepository.saveAndFlush(new PaymentAttempt(
                    transaction,
                    nextAttemptNumber,
                    "PayHere Sandbox checkout re-initiated."
            ));
        }

        PayHereCheckoutDataResponse checkoutData = null;
        if (request.paymentMethod() == PaymentMethod.PAYHERE_ONLINE) {
            String itemsSummary = buildItemsSummary(reservation, request.paymentPurpose());
            checkoutData = payHereGatewayService.buildCheckoutPayload(
                    transaction,
                    reservation,
                    customer,
                    itemsSummary
            );
        }

        PaymentTransactionResponse txResponse = toTransactionResponse(transaction, true);
        return new InitiatePaymentResponse(txResponse, checkoutData);
    }

    /**
     * Processes PayHere server-to-server notification callbacks (application/x-www-form-urlencoded).
     * Verifies merchant identity, cryptographic md5sig signature, order reference, amount, currency,
     * and enforces idempotency with PostgreSQL row-level locking.
     */
    @Transactional
    public PayHereNotifyAckResponse processPayHereNotification(
            String merchantId,
            String orderId,
            String paymentId,
            String payhereAmount,
            String payhereCurrency,
            String statusCode,
            String md5sig,
            String statusMessage
    ) {
        String fingerprint = payHereGatewayService.computeCallbackFingerprint(
                merchantId, orderId, paymentId, payhereAmount, payhereCurrency, statusCode
        );
        BigDecimal parsedAmount = parseBigDecimalOrNull(payhereAmount);

        if (merchantId == null || merchantId.isBlank()
                || orderId == null || orderId.isBlank()
                || payhereAmount == null || payhereAmount.isBlank()
                || payhereCurrency == null || payhereCurrency.isBlank()
                || statusCode == null || statusCode.isBlank()
                || md5sig == null || md5sig.isBlank()) {
            callbackAuditService.recordAuditedCallback(
                    null,
                    PaymentGatewayName.PAYHERE_SANDBOX,
                    paymentId,
                    orderId,
                    fingerprint,
                    statusCode,
                    parsedAmount,
                    payhereCurrency,
                    false,
                    CallbackProcessingStatus.REJECTED_INVALID_PAYLOAD,
                    "Required PayHere callback parameters were missing."
            );
            throw new PaymentCallbackRejectedException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_CALLBACK_PAYLOAD",
                    "Missing required PayHere notification parameters."
            );
        }

        if (!payHereGatewayService.isMerchantIdMatch(merchantId)) {
            log.warn("Rejected PayHere callback for order {}: merchant_id mismatch", orderId);
            callbackAuditService.recordAuditedCallback(
                    null,
                    PaymentGatewayName.PAYHERE_SANDBOX,
                    paymentId,
                    orderId,
                    fingerprint,
                    statusCode,
                    parsedAmount,
                    payhereCurrency,
                    false,
                    CallbackProcessingStatus.REJECTED_INVALID_MERCHANT,
                    "Callback merchant_id did not match configured sandbox merchant."
            );
            throw new PaymentCallbackRejectedException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_MERCHANT_ID",
                    "Merchant identity verification failed."
            );
        }

        boolean signatureValid = payHereGatewayService.verifyNotificationSignature(
                merchantId, orderId, payhereAmount, payhereCurrency, statusCode, md5sig
        );
        if (!signatureValid) {
            log.warn("Rejected PayHere callback for order {}: invalid md5sig", orderId);
            callbackAuditService.recordAuditedCallback(
                    null,
                    PaymentGatewayName.PAYHERE_SANDBOX,
                    paymentId,
                    orderId,
                    fingerprint,
                    statusCode,
                    parsedAmount,
                    payhereCurrency,
                    false,
                    CallbackProcessingStatus.REJECTED_INVALID_SIGNATURE,
                    "Callback md5sig verification failed."
            );
            throw new PaymentCallbackRejectedException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_CALLBACK_SIGNATURE",
                    "Callback signature verification failed."
            );
        }

        Optional<PaymentTransaction> txLookup = transactionRepository
                .findByInternalReference(orderId.trim());
        if (txLookup.isEmpty()) {
            log.warn("Rejected PayHere callback: unknown order_id {}", orderId);
            callbackAuditService.recordAuditedCallback(
                    null,
                    PaymentGatewayName.PAYHERE_SANDBOX,
                    paymentId,
                    orderId,
                    fingerprint,
                    statusCode,
                    parsedAmount,
                    payhereCurrency,
                    true,
                    CallbackProcessingStatus.REJECTED_UNKNOWN_ORDER,
                    "Order reference was not found."
            );
            throw new PaymentCallbackRejectedException(
                    HttpStatus.NOT_FOUND,
                    "UNKNOWN_PAYMENT_REFERENCE",
                    "Transaction reference was not found."
            );
        }

        // Enforce consistent global lock order: Reservation -> PaymentTransaction
        reservationRepository.findByIdForUpdate(txLookup.get().getReservation().getId());
        PaymentTransaction tx = transactionRepository.findByIdForUpdate(txLookup.get().getId())
                .orElseThrow(PaymentNotFoundException::new);

        if (!tx.getCurrency().equalsIgnoreCase(payhereCurrency.trim())) {
            callbackAuditService.recordAuditedCallback(
                    tx.getId(),
                    PaymentGatewayName.PAYHERE_SANDBOX,
                    paymentId,
                    orderId,
                    fingerprint,
                    statusCode,
                    parsedAmount,
                    payhereCurrency,
                    true,
                    CallbackProcessingStatus.REJECTED_CURRENCY_MISMATCH,
                    "Callback currency did not match persisted transaction currency."
            );
            throw new PaymentCallbackRejectedException(
                    HttpStatus.BAD_REQUEST,
                    "CALLBACK_CURRENCY_MISMATCH",
                    "Callback currency does not match transaction currency."
            );
        }

        if (parsedAmount == null || parsedAmount.setScale(2, RoundingMode.HALF_UP).compareTo(tx.getAmount()) != 0) {
            callbackAuditService.recordAuditedCallback(
                    tx.getId(),
                    PaymentGatewayName.PAYHERE_SANDBOX,
                    paymentId,
                    orderId,
                    fingerprint,
                    statusCode,
                    parsedAmount,
                    payhereCurrency,
                    true,
                    CallbackProcessingStatus.REJECTED_AMOUNT_MISMATCH,
                    "Callback amount did not match persisted transaction amount."
            );
            throw new PaymentCallbackRejectedException(
                    HttpStatus.BAD_REQUEST,
                    "CALLBACK_AMOUNT_MISMATCH",
                    "Callback amount does not match transaction amount."
            );
        }

        String trimmedCode = statusCode.trim();

        // Guard 1: Already-succeeded transaction must never be overwritten by duplicate/late non-chargeback events
        if (tx.getStatus() == PaymentStatus.SUCCEEDED) {
            if ("2".equals(trimmedCode)) {
                callbackRepository.saveAndFlush(new PaymentGatewayCallback(
                        tx,
                        PaymentGatewayName.PAYHERE_SANDBOX,
                        normalizeOptional(paymentId, 120),
                        orderId.trim(),
                        fingerprint,
                        trimmedCode,
                        parsedAmount.setScale(2, RoundingMode.HALF_UP),
                        payhereCurrency.trim().toUpperCase(Locale.ROOT),
                        true,
                        CallbackProcessingStatus.DUPLICATE_IGNORED,
                        "Duplicate verified success callback ignored idempotently."
                ));
                return new PayHereNotifyAckResponse(
                        tx.getInternalReference(),
                        CallbackProcessingStatus.DUPLICATE_IGNORED,
                        tx.getStatus(),
                        "Duplicate success notification ignored."
                );
            }
            if (!"-3".equals(trimmedCode)) {
                callbackRepository.saveAndFlush(new PaymentGatewayCallback(
                        tx,
                        PaymentGatewayName.PAYHERE_SANDBOX,
                        normalizeOptional(paymentId, 120),
                        orderId.trim(),
                        fingerprint,
                        trimmedCode,
                        parsedAmount.setScale(2, RoundingMode.HALF_UP),
                        payhereCurrency.trim().toUpperCase(Locale.ROOT),
                        true,
                        CallbackProcessingStatus.IGNORED_ALREADY_SUCCEEDED,
                        "Non-success callback ignored because payment is already verified as SUCCEEDED."
                ));
                return new PayHereNotifyAckResponse(
                        tx.getInternalReference(),
                        CallbackProcessingStatus.IGNORED_ALREADY_SUCCEEDED,
                        tx.getStatus(),
                        "Payment is already verified as succeeded; status preserved."
                );
            }
        }

        // Guard 2: Exact duplicate fingerprint already processed (e.g. duplicate failed/pending/cancelled callback)
        if (callbackRepository.existsByTransactionIdAndPayloadFingerprintAndProcessingStatus(
                tx.getId(), fingerprint, CallbackProcessingStatus.PROCESSED)) {
            callbackRepository.saveAndFlush(new PaymentGatewayCallback(
                    tx,
                    PaymentGatewayName.PAYHERE_SANDBOX,
                    normalizeOptional(paymentId, 120),
                    orderId.trim(),
                    fingerprint,
                    trimmedCode,
                    parsedAmount.setScale(2, RoundingMode.HALF_UP),
                    payhereCurrency.trim().toUpperCase(Locale.ROOT),
                    true,
                    CallbackProcessingStatus.DUPLICATE_IGNORED,
                    "Duplicate callback payload ignored idempotently."
            ));
            return new PayHereNotifyAckResponse(
                    tx.getInternalReference(),
                    CallbackProcessingStatus.DUPLICATE_IGNORED,
                    tx.getStatus(),
                    "Duplicate notification ignored."
            );
        }

        String safeMessage = sanitizeGatewayMessage(statusMessage, trimmedCode);
        PaymentAttempt latestAttempt = attemptRepository
                .findTopByTransactionIdOrderByAttemptNumberDesc(tx.getId())
                .orElseGet(() -> attemptRepository.saveAndFlush(new PaymentAttempt(
                        tx, 1, "PayHere callback received.")));

        switch (trimmedCode) {
            case "2" -> {
                if (transactionRepository.existsByReservationIdAndPaymentPurposeAndStatus(
                        tx.getReservation().getId(), tx.getPaymentPurpose(), PaymentStatus.SUCCEEDED)) {
                    callbackRepository.saveAndFlush(new PaymentGatewayCallback(
                            tx,
                            PaymentGatewayName.PAYHERE_SANDBOX,
                            normalizeOptional(paymentId, 120),
                            orderId.trim(),
                            fingerprint,
                            trimmedCode,
                            parsedAmount.setScale(2, RoundingMode.HALF_UP),
                            payhereCurrency.trim().toUpperCase(Locale.ROOT),
                            true,
                            CallbackProcessingStatus.IGNORED_ALREADY_SUCCEEDED,
                            "Another transaction already succeeded for this reservation stage."
                    ));
                    return new PayHereNotifyAckResponse(
                            tx.getInternalReference(),
                            CallbackProcessingStatus.IGNORED_ALREADY_SUCCEEDED,
                            tx.getStatus(),
                            "Stage already paid by another verified transaction."
                    );
                }

                tx.markSucceeded(paymentId);
                transactionRepository.saveAndFlush(tx);

                latestAttempt.updateOutcome(
                        PaymentAttemptStatus.SUCCEEDED,
                        paymentId,
                        trimmedCode,
                        safeMessage,
                        true
                );
                attemptRepository.saveAndFlush(latestAttempt);

                callbackRepository.saveAndFlush(new PaymentGatewayCallback(
                        tx,
                        PaymentGatewayName.PAYHERE_SANDBOX,
                        normalizeOptional(paymentId, 120),
                        orderId.trim(),
                        fingerprint,
                        trimmedCode,
                        parsedAmount.setScale(2, RoundingMode.HALF_UP),
                        payhereCurrency.trim().toUpperCase(Locale.ROOT),
                        true,
                        CallbackProcessingStatus.PROCESSED,
                        "Verified PayHere success callback applied."
                ));

                advanceReservationAfterVerifiedPayment(tx, tx.getCustomer());
                notificationPublisher.notifyPaymentSucceeded(tx);
            }
            case "0" -> {
                tx.recordPendingGatewayRef(paymentId);
                transactionRepository.saveAndFlush(tx);
                latestAttempt.updateOutcome(
                        PaymentAttemptStatus.PENDING,
                        paymentId,
                        trimmedCode,
                        safeMessage,
                        false
                );
                attemptRepository.saveAndFlush(latestAttempt);
                callbackRepository.saveAndFlush(new PaymentGatewayCallback(
                        tx,
                        PaymentGatewayName.PAYHERE_SANDBOX,
                        normalizeOptional(paymentId, 120),
                        orderId.trim(),
                        fingerprint,
                        trimmedCode,
                        parsedAmount.setScale(2, RoundingMode.HALF_UP),
                        payhereCurrency.trim().toUpperCase(Locale.ROOT),
                        true,
                        CallbackProcessingStatus.PROCESSED,
                        "PayHere pending callback recorded; awaiting final verification."
                ));
                notificationPublisher.notifyPaymentPending(tx, "Gateway reported payment is pending final verification.");
            }
            case "-1" -> {
                tx.markCancelled(paymentId, safeMessage);
                transactionRepository.saveAndFlush(tx);
                latestAttempt.updateOutcome(
                        PaymentAttemptStatus.CANCELLED,
                        paymentId,
                        trimmedCode,
                        safeMessage,
                        true
                );
                attemptRepository.saveAndFlush(latestAttempt);
                callbackRepository.saveAndFlush(new PaymentGatewayCallback(
                        tx,
                        PaymentGatewayName.PAYHERE_SANDBOX,
                        normalizeOptional(paymentId, 120),
                        orderId.trim(),
                        fingerprint,
                        trimmedCode,
                        parsedAmount.setScale(2, RoundingMode.HALF_UP),
                        payhereCurrency.trim().toUpperCase(Locale.ROOT),
                        true,
                        CallbackProcessingStatus.PROCESSED,
                        "PayHere cancelled callback recorded."
                ));
            }
            case "-2" -> {
                tx.markFailed(paymentId, safeMessage);
                transactionRepository.saveAndFlush(tx);
                latestAttempt.updateOutcome(
                        PaymentAttemptStatus.FAILED,
                        paymentId,
                        trimmedCode,
                        safeMessage,
                        true
                );
                attemptRepository.saveAndFlush(latestAttempt);
                callbackRepository.saveAndFlush(new PaymentGatewayCallback(
                        tx,
                        PaymentGatewayName.PAYHERE_SANDBOX,
                        normalizeOptional(paymentId, 120),
                        orderId.trim(),
                        fingerprint,
                        trimmedCode,
                        parsedAmount.setScale(2, RoundingMode.HALF_UP),
                        payhereCurrency.trim().toUpperCase(Locale.ROOT),
                        true,
                        CallbackProcessingStatus.PROCESSED,
                        "PayHere failed callback recorded."
                ));
                notificationPublisher.notifyPaymentFailed(tx, safeMessage);
            }
            case "-3" -> {
                tx.markChargedBack(paymentId, safeMessage);
                transactionRepository.saveAndFlush(tx);
                latestAttempt.updateOutcome(
                        PaymentAttemptStatus.CHARGED_BACK,
                        paymentId,
                        trimmedCode,
                        safeMessage,
                        true
                );
                attemptRepository.saveAndFlush(latestAttempt);
                callbackRepository.saveAndFlush(new PaymentGatewayCallback(
                        tx,
                        PaymentGatewayName.PAYHERE_SANDBOX,
                        normalizeOptional(paymentId, 120),
                        orderId.trim(),
                        fingerprint,
                        trimmedCode,
                        parsedAmount.setScale(2, RoundingMode.HALF_UP),
                        payhereCurrency.trim().toUpperCase(Locale.ROOT),
                        true,
                        CallbackProcessingStatus.PROCESSED,
                        "PayHere chargeback callback recorded."
                ));
                notificationPublisher.notifyPaymentFailed(tx, safeMessage);
            }
            default -> {
                callbackAuditService.recordAuditedCallback(
                        tx.getId(),
                        PaymentGatewayName.PAYHERE_SANDBOX,
                        paymentId,
                        orderId,
                        fingerprint,
                        trimmedCode,
                        parsedAmount.setScale(2, RoundingMode.HALF_UP),
                        payhereCurrency,
                        true,
                        CallbackProcessingStatus.REJECTED_INVALID_PAYLOAD,
                        "Unsupported PayHere status_code: " + trimmedCode
                );
                throw new PaymentCallbackRejectedException(
                        HttpStatus.BAD_REQUEST,
                        "UNSUPPORTED_STATUS_CODE",
                        "Unsupported PayHere payment status code."
                );
            }
        }

        return new PayHereNotifyAckResponse(
                tx.getInternalReference(),
                CallbackProcessingStatus.PROCESSED,
                tx.getStatus(),
                "Notification processed."
        );
    }

    @Transactional
    public PaymentTransactionResponse confirmPhysicalPayment(
            AuthenticatedUserPrincipal principal,
            ConfirmPhysicalPaymentRequest request
    ) {
        User actor = requireActiveUser(principal.userId());

        PaymentTransaction txLookup = transactionRepository.findWithDetailsById(request.transactionId())
                .orElseThrow(PaymentNotFoundException::new);
        reservationRepository.findByIdForUpdate(txLookup.getReservation().getId());
        PaymentTransaction locked = transactionRepository.findByIdForUpdate(txLookup.getId())
                .orElseThrow(PaymentNotFoundException::new);
        PaymentTransaction tx = transactionRepository.findWithDetailsById(locked.getId())
                .orElseThrow(PaymentNotFoundException::new);

        assertCanConfirmPhysicalPayment(principal, tx);

        if (tx.getPaymentMethod() != PaymentMethod.PAY_AT_SHOP) {
            throw new PaymentConflictException(
                    "Only pay-at-shop transactions can be confirmed physically.");
        }

        if (tx.getStatus() == PaymentStatus.SUCCEEDED
                || physicalConfirmationRepository.findByTransactionId(tx.getId()).isPresent()) {
            throw new PaymentConflictException(
                    "This physical payment has already been confirmed.");
        }

        if (tx.getStatus() != PaymentStatus.PENDING) {
            throw new PaymentConflictException(
                    "Cannot confirm physical payment because transaction is in status " + tx.getStatus() + ".");
        }

        if (request.currency() != null && !request.currency().isBlank()
                && !request.currency().trim().equalsIgnoreCase(tx.getCurrency())) {
            throw new PaymentValidationException(
                    "Confirmed currency does not match transaction currency.",
                    Map.of("currency", "Expected currency " + tx.getCurrency() + ".")
            );
        }

        BigDecimal confirmedAmount = request.confirmedAmount().setScale(2, RoundingMode.HALF_UP);
        if (confirmedAmount.compareTo(tx.getAmount()) != 0) {
            throw new PaymentValidationException(
                    "Partial or mismatched physical payments are not supported; confirmed amount must match the exact outstanding charge.",
                    Map.of("confirmedAmount", "Exact expected amount is " + tx.getAmount() + " " + tx.getCurrency() + ".")
            );
        }

        if (transactionRepository.existsByReservationIdAndPaymentPurposeAndStatus(
                tx.getReservation().getId(), tx.getPaymentPurpose(), PaymentStatus.SUCCEEDED)) {
            throw new PaymentConflictException(
                    "Another payment has already completed this reservation payment stage.");
        }

        String receiptRef = normalizeOptional(request.receiptReference(), 100);
        String notes = normalizeOptional(request.notes(), 500);

        physicalConfirmationRepository.saveAndFlush(new PhysicalPaymentConfirmation(
                tx,
                tx.getReservation(),
                tx.getPaymentPurpose(),
                confirmedAmount,
                tx.getCurrency(),
                actor,
                receiptRef,
                notes
        ));

        tx.markSucceeded(receiptRef);
        transactionRepository.saveAndFlush(tx);

        PaymentAttempt latestAttempt = attemptRepository
                .findTopByTransactionIdOrderByAttemptNumberDesc(tx.getId())
                .orElseGet(() -> attemptRepository.saveAndFlush(new PaymentAttempt(
                        tx, 1, "Pay-at-shop confirmation recorded.")));
        latestAttempt.updateOutcome(
                PaymentAttemptStatus.SUCCEEDED,
                receiptRef,
                "CONFIRMED",
                "Physical payment confirmed by " + actor.getFullName() + ".",
                true
        );
        attemptRepository.saveAndFlush(latestAttempt);

        advanceReservationAfterVerifiedPayment(tx, actor);
        notificationPublisher.notifyPayAtShopConfirmed(tx, receiptRef);

        return toTransactionResponse(tx, true);
    }

    @Transactional(readOnly = true)
    public PaymentTransactionResponse getTransaction(
            AuthenticatedUserPrincipal principal,
            UUID paymentId
    ) {
        requireActiveUser(principal.userId());
        PaymentTransaction tx = transactionRepository.findWithDetailsById(paymentId)
                .orElseThrow(PaymentNotFoundException::new);
        assertCanViewTransaction(principal, tx);
        return toTransactionResponse(tx, true);
    }

    @Transactional(readOnly = true)
    public ReservationPaymentSummaryResponse getReservationPayments(
            AuthenticatedUserPrincipal principal,
            UUID reservationId
    ) {
        requireActiveUser(principal.userId());
        Reservation reservation = reservationRepository.findWithDetailsById(reservationId)
                .orElseThrow(ReservationNotFoundException::new);
        assertCanViewReservation(principal, reservation);

        ProviderPaymentSettingsService.EffectivePaymentMethods methods =
                paymentSettingsService.getEffectiveMethodsForProfile(reservation.getProviderProfile().getId());

        Optional<ReservationChargeBreakdown> breakdownOpt = breakdownRepository.findByReservationId(reservationId);
        Optional<RentalSettlement> settlementOpt = settlementRepository.findWithDetailsByReservationId(reservationId);

        BigDecimal rentalSubtotal = breakdownOpt
                .map(ReservationChargeBreakdown::getRentalSubtotal)
                .orElse(reservation.getTotalRentalAmount())
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal refundableDeposit = breakdownOpt
                .map(ReservationChargeBreakdown::getRefundableDeposit)
                .orElse(reservation.getTotalDepositAmount())
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal advanceDue = breakdownOpt
                .map(ReservationChargeBreakdown::getAdvanceAmountDue)
                .orElse(ZERO)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal remainingPickup = breakdownOpt
                .map(ReservationChargeBreakdown::getRemainingPickupAmount)
                .orElse(rentalSubtotal)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal additionalCharges = breakdownOpt
                .map(ReservationChargeBreakdown::getAdditionalChargesTotal)
                .orElse(ZERO)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal finalAdditionalDue = settlementOpt
                .map(RentalSettlement::getFinalAdditionalAmountDue)
                .orElse(ZERO)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal finalRefundable = settlementOpt
                .map(RentalSettlement::getFinalRefundableAmount)
                .orElse(ZERO)
                .setScale(2, RoundingMode.HALF_UP);

        List<PaymentTransaction> transactions = transactionRepository
                .findAllByReservationIdOrderByCreatedAtDesc(reservationId);
        List<PaymentTransactionResponse> txResponses = toTransactionResponseList(transactions);

        boolean advancePaid = hasSucceededPurpose(transactions, PaymentPurpose.ADVANCE_PAYMENT);
        boolean remainingPaid = hasSucceededPurpose(transactions, PaymentPurpose.REMAINING_PICKUP);
        boolean additionalPaid = hasSucceededPurpose(transactions, PaymentPurpose.ADDITIONAL_CHARGES);
        boolean finalSettlementPaid = hasSucceededPurpose(transactions, PaymentPurpose.FINAL_SETTLEMENT);

        BigDecimal totalVerifiedPaid = transactions.stream()
                .filter(t -> t.getStatus() == PaymentStatus.SUCCEEDED)
                .map(PaymentTransaction::getAmount)
                .reduce(ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        return new ReservationPaymentSummaryResponse(
                reservation.getId(),
                reservation.getReservationReference(),
                reservation.getStatus(),
                configuredCurrency(),
                methods.onlinePaymentEnabled(),
                methods.payAtShopEnabled(),
                rentalSubtotal,
                refundableDeposit,
                advanceDue,
                advancePaid,
                remainingPickup,
                remainingPaid,
                additionalCharges,
                additionalPaid,
                settlementOpt.map(RentalSettlement::getStatus).orElse(null),
                finalAdditionalDue,
                finalSettlementPaid,
                finalRefundable,
                totalVerifiedPaid,
                txResponses
        );
    }

    @Transactional(readOnly = true)
    public List<PaymentTransactionResponse> listCustomerHistory(AuthenticatedUserPrincipal principal) {
        requireActiveUser(principal.userId());
        List<PaymentTransaction> transactions = transactionRepository
                .findAllByCustomerIdOrderByCreatedAtDesc(principal.userId());
        return toTransactionResponseList(transactions);
    }

    @Transactional(readOnly = true)
    public List<PaymentTransactionResponse> listProviderHistory(
            AuthenticatedUserPrincipal principal,
            String rawStatus,
            String rawMethod
    ) {
        requireActiveUser(principal.userId());
        PaymentStatus statusFilter = parseOptionalPaymentStatus(rawStatus);
        PaymentMethod methodFilter = parseOptionalPaymentMethod(rawMethod);

        List<PaymentTransaction> transactions = isAdmin(principal)
                ? transactionRepository.findAllByOrderByCreatedAtDesc()
                : transactionRepository.findAllByProviderUserIdOrderByCreatedAtDesc(principal.userId());

        List<PaymentTransaction> filtered = transactions.stream()
                .filter(t -> statusFilter == null || t.getStatus() == statusFilter)
                .filter(t -> methodFilter == null || t.getPaymentMethod() == methodFilter)
                .toList();
        return toTransactionResponseList(filtered);
    }

    private AuthoritativeCharge resolveAuthoritativeCharge(Reservation reservation, PaymentPurpose purpose) {
        if (reservation.getStatus() == ReservationStatus.CANCELLED) {
            throw new PaymentConflictException("Payments cannot be initiated for a cancelled reservation.");
        }

        Optional<ReservationChargeBreakdown> breakdownOpt = breakdownRepository.findByReservationId(reservation.getId());
        ReservationChargeBreakdown breakdown = breakdownOpt.orElse(null);

        return switch (purpose) {
            case ADVANCE_PAYMENT -> {
                if (reservation.getStatus() != ReservationStatus.RESERVED) {
                    throw new PaymentConflictException(
                            "Advance payment can only be initiated when the reservation is in RESERVED status.");
                }
                BigDecimal amount = breakdown != null
                        ? breakdown.getAdvanceAmountDue().setScale(2, RoundingMode.HALF_UP)
                        : ZERO;
                if (amount.compareTo(BigDecimal.ZERO) <= 0) {
                    throw new PaymentValidationException(
                            "No advance payment is configured for this reservation.",
                            Map.of("paymentPurpose", "Advance payment amount due is 0.00.")
                    );
                }
                yield new AuthoritativeCharge(amount, breakdown, null);
            }
            case REMAINING_PICKUP -> {
                BigDecimal advanceDue = breakdown != null
                        ? breakdown.getAdvanceAmountDue().setScale(2, RoundingMode.HALF_UP)
                        : ZERO;
                boolean validStatus = reservation.getStatus() == ReservationStatus.ADVANCE_PAID
                        || (reservation.getStatus() == ReservationStatus.RESERVED && advanceDue.compareTo(BigDecimal.ZERO) == 0);
                if (!validStatus) {
                    throw new PaymentConflictException(
                            "Remaining pickup payment requires the reservation to be in ADVANCE_PAID status (or RESERVED when no advance is required).");
                }
                BigDecimal amount = breakdown != null
                        ? breakdown.getRemainingPickupAmount().setScale(2, RoundingMode.HALF_UP)
                        : reservation.getTotalRentalAmount().setScale(2, RoundingMode.HALF_UP);
                if (amount.compareTo(BigDecimal.ZERO) <= 0) {
                    throw new PaymentValidationException(
                            "No remaining pickup rental amount is due for this reservation.",
                            Map.of("paymentPurpose", "Remaining pickup amount due is 0.00.")
                    );
                }
                yield new AuthoritativeCharge(amount, breakdown, null);
            }
            case ADDITIONAL_CHARGES -> {
                if (reservation.getStatus() == ReservationStatus.FINAL_SETTLEMENT) {
                    throw new PaymentConflictException(
                            "Reservation has already reached FINAL_SETTLEMENT.");
                }
                BigDecimal amount = breakdown != null
                        ? breakdown.getAdditionalChargesTotal().setScale(2, RoundingMode.HALF_UP)
                        : ZERO;
                if (amount.compareTo(BigDecimal.ZERO) <= 0) {
                    throw new PaymentValidationException(
                            "No additional charges are due for this reservation.",
                            Map.of("paymentPurpose", "Additional charges amount is 0.00.")
                    );
                }
                yield new AuthoritativeCharge(amount, breakdown, null);
            }
            case FINAL_SETTLEMENT -> {
                if (reservation.getStatus() != ReservationStatus.RETURNED
                        && reservation.getStatus() != ReservationStatus.QUALITY_TEST
                        && reservation.getStatus() != ReservationStatus.FINAL_SETTLEMENT) {
                    throw new PaymentConflictException(
                            "Final settlement payment is only available after the item has been returned.");
                }
                RentalSettlement settlement = settlementRepository
                        .findWithDetailsByReservationId(reservation.getId())
                        .orElseThrow(() -> new PaymentValidationException(
                                "Final settlement has not been calculated by the provider yet.",
                                Map.of("paymentPurpose", "A settlement calculation is required before paying final settlement.")
                        ));
                BigDecimal amount = settlement.getFinalAdditionalAmountDue().setScale(2, RoundingMode.HALF_UP);
                if (amount.compareTo(BigDecimal.ZERO) <= 0) {
                    throw new PaymentValidationException(
                            "No additional customer payment is due on this settlement.",
                            Map.of("paymentPurpose", "Final additional amount due is 0.00.")
                    );
                }
                yield new AuthoritativeCharge(amount, breakdown, settlement);
            }
        };
    }

    /**
     * Advances the reservation strictly along its valid operational lifecycle ONLY after a verified
     * gateway success callback or authorized physical payment confirmation.
     */
    private void advanceReservationAfterVerifiedPayment(PaymentTransaction tx, User actor) {
        Reservation locked = reservationRepository.findByIdForUpdate(tx.getReservation().getId())
                .orElseThrow(ReservationNotFoundException::new);

        String methodLabel = tx.getPaymentMethod() == PaymentMethod.PAYHERE_ONLINE
                ? "PayHere Sandbox"
                : "pay-at-shop confirmation";

        switch (tx.getPaymentPurpose()) {
            case ADVANCE_PAYMENT -> {
                if (locked.getStatus() == ReservationStatus.RESERVED) {
                    transitionAndRecord(
                            locked,
                            ReservationStatus.ADVANCE_PAID,
                            actor,
                            "Advance payment verified (" + methodLabel + ", ref " + tx.getInternalReference() + ")."
                    );
                }
            }
            case REMAINING_PICKUP -> {
                if (locked.getStatus() == ReservationStatus.RESERVED) {
                    transitionAndRecord(
                            locked,
                            ReservationStatus.ADVANCE_PAID,
                            actor,
                            "Zero advance requirement satisfied before pickup payment."
                    );
                }
                if (locked.getStatus() == ReservationStatus.ADVANCE_PAID) {
                    transitionAndRecord(
                            locked,
                            ReservationStatus.RENTED,
                            actor,
                            "Remaining rental payment verified (" + methodLabel + ", ref " + tx.getInternalReference() + ")."
                    );
                }
            }
            case ADDITIONAL_CHARGES -> {
                // Additional charges do not force an operational status jump on their own.
            }
            case FINAL_SETTLEMENT -> {
                if (locked.getStatus() == ReservationStatus.QUALITY_TEST) {
                    transitionAndRecord(
                            locked,
                            ReservationStatus.FINAL_SETTLEMENT,
                            actor,
                            "Final settlement payment verified (" + methodLabel + ", ref " + tx.getInternalReference() + ")."
                    );
                }
            }
        }
    }

    private void transitionAndRecord(
            Reservation reservation,
            ReservationStatus targetStatus,
            User actor,
            String note
    ) {
        ReservationStatus previous = reservation.getStatus();
        if (!previous.canTransitionOperationallyTo(targetStatus)) {
            return;
        }
        reservation.transitionTo(targetStatus);
        reservationRepository.saveAndFlush(reservation);
        statusHistoryRepository.saveAndFlush(new ReservationStatusHistory(
                reservation,
                previous,
                targetStatus,
                actor,
                note
        ));
    }

    private List<PaymentTransactionResponse> toTransactionResponseList(List<PaymentTransaction> transactions) {
        if (transactions.isEmpty()) {
            return List.of();
        }
        List<UUID> txIds = transactions.stream().map(PaymentTransaction::getId).toList();
        Map<UUID, List<PaymentAttemptResponse>> attemptsByTx = attemptRepository
                .findAllByTransactionIdInOrderByTransactionIdAscAttemptNumberAsc(txIds)
                .stream()
                .collect(Collectors.groupingBy(
                        a -> a.getTransaction().getId(),
                        Collectors.mapping(PaymentAttemptResponse::from, Collectors.toList())
                ));
        Map<UUID, PhysicalPaymentConfirmationResponse> confirmationsByTx = physicalConfirmationRepository
                .findAllByTransactionIdIn(txIds)
                .stream()
                .collect(Collectors.toMap(
                        c -> c.getTransaction().getId(),
                        PhysicalPaymentConfirmationResponse::from
                ));

        return transactions.stream()
                .map(tx -> PaymentTransactionResponse.from(
                        tx,
                        attemptsByTx.getOrDefault(tx.getId(), List.of()),
                        confirmationsByTx.get(tx.getId()),
                        List.of()
                ))
                .toList();
    }

    private PaymentTransactionResponse toTransactionResponse(PaymentTransaction tx, boolean includeCallbacks) {
        List<PaymentAttemptResponse> attempts = attemptRepository
                .findAllByTransactionIdOrderByAttemptNumberAsc(tx.getId())
                .stream()
                .map(PaymentAttemptResponse::from)
                .toList();
        PhysicalPaymentConfirmationResponse confirmation = physicalConfirmationRepository
                .findByTransactionId(tx.getId())
                .map(PhysicalPaymentConfirmationResponse::from)
                .orElse(null);
        List<PaymentGatewayCallbackResponse> callbacks = includeCallbacks
                ? callbackRepository.findAllByTransactionIdOrderByReceivedAtDesc(tx.getId())
                        .stream()
                        .map(PaymentGatewayCallbackResponse::from)
                        .toList()
                : List.of();
        return PaymentTransactionResponse.from(tx, attempts, confirmation, callbacks);
    }

    private String buildItemsSummary(Reservation reservation, PaymentPurpose purpose) {
        List<ReservationItem> items = reservationItemRepository
                .findAllByReservationIdOrderByCreatedAtAsc(reservation.getId());
        String baseNames = items.isEmpty()
                ? reservation.getReservationReference()
                : items.stream().map(ReservationItem::getItemNameSnapshot).limit(2).collect(Collectors.joining(", "));
        String summary = "Lendivo " + formatPurposeLabel(purpose) + " - " + baseNames;
        return summary.length() > 100 ? summary.substring(0, 100) : summary;
    }

    private void assertCanViewReservation(AuthenticatedUserPrincipal principal, Reservation reservation) {
        if (isAdmin(principal)) {
            return;
        }
        boolean isCustomer = reservation.getCustomer().getId().equals(principal.userId());
        boolean isProvider = reservation.getProviderUser().getId().equals(principal.userId());
        if (!isCustomer && !isProvider) {
            throw new PaymentAccessDeniedException(
                    "You do not have permission to view payments for this reservation.");
        }
    }

    private void assertCanViewTransaction(AuthenticatedUserPrincipal principal, PaymentTransaction tx) {
        if (isAdmin(principal)) {
            return;
        }
        boolean isCustomer = tx.getCustomer().getId().equals(principal.userId());
        boolean isProvider = tx.getProviderUser().getId().equals(principal.userId());
        if (!isCustomer && !isProvider) {
            throw new PaymentAccessDeniedException(
                    "You do not have permission to view this payment transaction.");
        }
    }

    private void assertCanConfirmPhysicalPayment(AuthenticatedUserPrincipal principal, PaymentTransaction tx) {
        if (isAdmin(principal)) {
            return;
        }
        if (tx.getCustomer().getId().equals(principal.userId())) {
            throw new PaymentAccessDeniedException(
                    "Customers cannot confirm their own physical payments.");
        }
        boolean hasProviderRole = principal.roles().contains(RoleCode.SHOP_OWNER)
                || principal.roles().contains(RoleCode.INDIVIDUAL_LENDER);
        if (!hasProviderRole || !tx.getProviderUser().getId().equals(principal.userId())) {
            throw new PaymentAccessDeniedException(
                    "Only the owning provider can confirm physical payments for this reservation.");
        }
    }

    private User requireActiveUser(UUID userId) {
        User user = userRepository.findWithRolesById(userId)
                .orElseThrow(() -> new PaymentAccessDeniedException("Account is not active."));
        if (!user.isActive()) {
            throw new PaymentAccessDeniedException("Inactive accounts cannot perform payment actions.");
        }
        return user;
    }

    private String configuredCurrency() {
        String c = paymentProperties.getDefaultCurrency();
        return (c == null || c.isBlank()) ? "LKR" : c.trim().toUpperCase(Locale.ROOT);
    }

    private static boolean isAdmin(AuthenticatedUserPrincipal principal) {
        return principal.roles().contains(RoleCode.ADMIN);
    }

    private static boolean hasSucceededPurpose(List<PaymentTransaction> transactions, PaymentPurpose purpose) {
        return transactions.stream()
                .anyMatch(t -> t.getPaymentPurpose() == purpose && t.getStatus() == PaymentStatus.SUCCEEDED);
    }

    private static String generateInternalReference() {
        String datePart = LocalDate.now().format(REF_DATE_FORMAT);
        String randomPart = UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase(Locale.ROOT);
        return "PAY-" + datePart + "-" + randomPart;
    }

    private static String formatPurposeLabel(PaymentPurpose purpose) {
        return switch (purpose) {
            case ADVANCE_PAYMENT -> "Advance Payment";
            case REMAINING_PICKUP -> "Remaining Pickup Payment";
            case ADDITIONAL_CHARGES -> "Additional Charges";
            case FINAL_SETTLEMENT -> "Final Settlement";
        };
    }

    private static BigDecimal parseBigDecimalOrNull(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return new BigDecimal(raw.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static String sanitizeGatewayMessage(String rawMessage, String statusCode) {
        if (rawMessage != null && !rawMessage.isBlank()) {
            String trimmed = rawMessage.trim();
            return trimmed.length() > 300 ? trimmed.substring(0, 300) : trimmed;
        }
        return switch (statusCode) {
            case "2" -> "PayHere Sandbox payment verified successfully.";
            case "0" -> "PayHere Sandbox payment is pending.";
            case "-1" -> "PayHere Sandbox payment was cancelled.";
            case "-2" -> "PayHere Sandbox payment failed.";
            case "-3" -> "PayHere Sandbox payment was charged back.";
            default -> "PayHere Sandbox notification received.";
        };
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

    private static PaymentStatus parseOptionalPaymentStatus(String raw) {
        if (raw == null || raw.isBlank() || raw.equalsIgnoreCase("ALL")) {
            return null;
        }
        try {
            return PaymentStatus.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new PaymentValidationException(
                    "Invalid payment status filter.",
                    Map.of("status", "Unsupported payment status value.")
            );
        }
    }

    private static PaymentMethod parseOptionalPaymentMethod(String raw) {
        if (raw == null || raw.isBlank() || raw.equalsIgnoreCase("ALL")) {
            return null;
        }
        try {
            return PaymentMethod.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new PaymentValidationException(
                    "Invalid payment method filter.",
                    Map.of("paymentMethod", "Unsupported payment method value.")
            );
        }
    }

    private record AuthoritativeCharge(
            BigDecimal amount,
            ReservationChargeBreakdown breakdown,
            RentalSettlement settlement
    ) {
    }
}
