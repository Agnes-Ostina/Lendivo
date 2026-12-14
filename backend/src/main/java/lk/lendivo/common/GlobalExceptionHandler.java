package lk.lendivo.common;

import jakarta.servlet.http.HttpServletRequest;
import java.util.LinkedHashMap;
import java.util.Map;
import lk.lendivo.admin.exception.AdminAccessDeniedException;
import lk.lendivo.admin.exception.AdminConflictException;
import lk.lendivo.admin.exception.AdminNotFoundException;
import lk.lendivo.admin.exception.AdminValidationException;
import lk.lendivo.catalogue.exception.ItemCategoryNotFoundException;
import lk.lendivo.catalogue.exception.RentalItemAccessDeniedException;
import lk.lendivo.catalogue.exception.RentalItemImageNotFoundException;
import lk.lendivo.catalogue.exception.RentalItemNotFoundException;
import lk.lendivo.catalogue.exception.RentalItemValidationException;
import lk.lendivo.identity.service.DuplicateEmailException;
import lk.lendivo.identity.service.ForbiddenRoleRegistrationException;
import lk.lendivo.identity.service.InvalidCredentialsException;
import lk.lendivo.identity.service.InvalidRoleException;
import lk.lendivo.inspection.exception.DuplicateAcknowledgementException;
import lk.lendivo.inspection.exception.DuplicateInspectionException;
import lk.lendivo.inspection.exception.InspectionAccessDeniedException;
import lk.lendivo.inspection.exception.InspectionNotFoundException;
import lk.lendivo.inspection.exception.InspectionValidationException;
import lk.lendivo.inspection.exception.InvalidInspectionTransitionException;
import lk.lendivo.marketplace.exception.MarketplaceItemNotFoundException;
import lk.lendivo.marketplace.exception.MarketplaceValidationException;
import lk.lendivo.notification.exception.NotificationAccessDeniedException;
import lk.lendivo.notification.exception.NotificationNotFoundException;
import lk.lendivo.notification.exception.NotificationValidationException;
import lk.lendivo.payment.exception.PaymentAccessDeniedException;
import lk.lendivo.payment.exception.PaymentCallbackRejectedException;
import lk.lendivo.payment.exception.PaymentConflictException;
import lk.lendivo.payment.exception.PaymentGatewayConfigurationException;
import lk.lendivo.payment.exception.PaymentNotFoundException;
import lk.lendivo.payment.exception.PaymentValidationException;
import lk.lendivo.pricing.exception.PricingAccessDeniedException;
import lk.lendivo.pricing.exception.PricingRuleNotFoundException;
import lk.lendivo.pricing.exception.PricingValidationException;
import lk.lendivo.pricing.exception.SettlementConflictException;
import lk.lendivo.pricing.exception.SettlementNotFoundException;
import lk.lendivo.reservation.exception.InsufficientAvailabilityException;
import lk.lendivo.reservation.exception.InvalidReservationTransitionException;
import lk.lendivo.reservation.exception.ReservationAccessDeniedException;
import lk.lendivo.reservation.exception.ReservationNotFoundException;
import lk.lendivo.reservation.exception.ReservationValidationException;
import lk.lendivo.provider.exception.DuplicateProviderProfileException;
import lk.lendivo.provider.exception.ImmutableProviderFieldException;
import lk.lendivo.provider.exception.ProviderNotApprovedException;
import lk.lendivo.provider.exception.ProviderOwnershipException;
import lk.lendivo.provider.exception.ProviderProfileNotFoundException;
import lk.lendivo.provider.exception.ProviderRoleMismatchException;
import lk.lendivo.provider.exception.ProviderValidationException;
import lk.lendivo.relocation.exception.RelocationAccessDeniedException;
import lk.lendivo.relocation.exception.RelocationConflictException;
import lk.lendivo.relocation.exception.RelocationImageNotFoundException;
import lk.lendivo.relocation.exception.RelocationOfferNotFoundException;
import lk.lendivo.relocation.exception.RelocationSubmissionNotFoundException;
import lk.lendivo.relocation.exception.RelocationValidationException;
import lk.lendivo.shop.exception.DuplicateShopException;
import lk.lendivo.shop.exception.DuplicateShopLocationException;
import lk.lendivo.shop.exception.ShopAccessDeniedException;
import lk.lendivo.shop.exception.ShopLocationNotFoundException;
import lk.lendivo.shop.exception.ShopNotFoundException;
import lk.lendivo.shop.exception.ShopValidationException;
import lk.lendivo.storage.StorageException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleValidation(
            MethodArgumentNotValidException ex,
            HttpServletRequest request
    ) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.putIfAbsent(error.getField(), error.getDefaultMessage());
        }
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ApiErrorResponse.withFieldErrors(
                        HttpStatus.BAD_REQUEST.value(),
                        HttpStatus.BAD_REQUEST.name(),
                        "VALIDATION_ERROR",
                        "Validation failed.",
                        request.getRequestURI(),
                        fieldErrors
                ));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> handleUnreadableBody(
            HttpMessageNotReadableException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.BAD_REQUEST, "MALFORMED_REQUEST", "Request body is missing or invalid.", request);
    }

    @ExceptionHandler(InvalidRoleException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidRole(
            InvalidRoleException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.BAD_REQUEST, "INVALID_ROLE", ex.getMessage(), request);
    }

    @ExceptionHandler(ForbiddenRoleRegistrationException.class)
    public ResponseEntity<ApiErrorResponse> handleForbiddenRoleRegistration(
            ForbiddenRoleRegistrationException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.FORBIDDEN, "ROLE_NOT_ALLOWED", ex.getMessage(), request);
    }

    @ExceptionHandler(DuplicateEmailException.class)
    public ResponseEntity<ApiErrorResponse> handleDuplicateEmail(
            DuplicateEmailException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.CONFLICT, "DUPLICATE_EMAIL", ex.getMessage(), request);
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidCredentials(
            InvalidCredentialsException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", ex.getMessage(), request);
    }

    @ExceptionHandler(DuplicateProviderProfileException.class)
    public ResponseEntity<ApiErrorResponse> handleDuplicateProviderProfile(
            DuplicateProviderProfileException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.CONFLICT, "DUPLICATE_PROVIDER_PROFILE", ex.getMessage(), request);
    }

    @ExceptionHandler(ProviderProfileNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleProviderProfileNotFound(
            ProviderProfileNotFoundException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.NOT_FOUND, "PROVIDER_PROFILE_NOT_FOUND", ex.getMessage(), request);
    }

    @ExceptionHandler(ProviderRoleMismatchException.class)
    public ResponseEntity<ApiErrorResponse> handleProviderRoleMismatch(
            ProviderRoleMismatchException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.FORBIDDEN, "PROVIDER_ROLE_MISMATCH", ex.getMessage(), request);
    }

    @ExceptionHandler(ProviderOwnershipException.class)
    public ResponseEntity<ApiErrorResponse> handleProviderOwnershipViolation(
            ProviderOwnershipException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.FORBIDDEN, "PROVIDER_OWNERSHIP_VIOLATION", ex.getMessage(), request);
    }

    @ExceptionHandler(ImmutableProviderFieldException.class)
    public ResponseEntity<ApiErrorResponse> handleImmutableProviderField(
            ImmutableProviderFieldException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.BAD_REQUEST, "IMMUTABLE_FIELD_UPDATE", ex.getMessage(), request);
    }

    @ExceptionHandler(ProviderNotApprovedException.class)
    public ResponseEntity<ApiErrorResponse> handleProviderNotApproved(
            ProviderNotApprovedException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.FORBIDDEN, "PROVIDER_NOT_APPROVED", ex.getMessage(), request);
    }

    @ExceptionHandler(ProviderValidationException.class)
    public ResponseEntity<ApiErrorResponse> handleProviderValidation(
            ProviderValidationException ex,
            HttpServletRequest request
    ) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ApiErrorResponse.withFieldErrors(
                        HttpStatus.BAD_REQUEST.value(),
                        HttpStatus.BAD_REQUEST.name(),
                        "VALIDATION_ERROR",
                        ex.getMessage(),
                        request.getRequestURI(),
                        ex.getFieldErrors()
                ));
    }

    @ExceptionHandler(ShopNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleShopNotFound(
            ShopNotFoundException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.NOT_FOUND, "SHOP_NOT_FOUND", ex.getMessage(), request);
    }

    @ExceptionHandler(ShopLocationNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleShopLocationNotFound(
            ShopLocationNotFoundException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.NOT_FOUND, "SHOP_LOCATION_NOT_FOUND", ex.getMessage(), request);
    }

    @ExceptionHandler(ShopAccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> handleShopAccessDenied(
            ShopAccessDeniedException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.FORBIDDEN, "SHOP_ACCESS_DENIED", ex.getMessage(), request);
    }

    @ExceptionHandler(DuplicateShopException.class)
    public ResponseEntity<ApiErrorResponse> handleDuplicateShop(
            DuplicateShopException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.CONFLICT, "DUPLICATE_SHOP", ex.getMessage(), request);
    }

    @ExceptionHandler(DuplicateShopLocationException.class)
    public ResponseEntity<ApiErrorResponse> handleDuplicateShopLocation(
            DuplicateShopLocationException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.CONFLICT, "DUPLICATE_SHOP_LOCATION", ex.getMessage(), request);
    }

    @ExceptionHandler(ShopValidationException.class)
    public ResponseEntity<ApiErrorResponse> handleShopValidation(
            ShopValidationException ex,
            HttpServletRequest request
    ) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ApiErrorResponse.withFieldErrors(
                        HttpStatus.BAD_REQUEST.value(),
                        HttpStatus.BAD_REQUEST.name(),
                        "VALIDATION_ERROR",
                        ex.getMessage(),
                        request.getRequestURI(),
                        ex.getFieldErrors()
                ));
    }

    @ExceptionHandler(ItemCategoryNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleItemCategoryNotFound(
            ItemCategoryNotFoundException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.BAD_REQUEST, "INVALID_CATEGORY", ex.getMessage(), request);
    }

    @ExceptionHandler(RentalItemNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleRentalItemNotFound(
            RentalItemNotFoundException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.NOT_FOUND, "RENTAL_ITEM_NOT_FOUND", ex.getMessage(), request);
    }

    @ExceptionHandler(RentalItemImageNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleRentalItemImageNotFound(
            RentalItemImageNotFoundException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.NOT_FOUND, "RENTAL_ITEM_IMAGE_NOT_FOUND", ex.getMessage(), request);
    }

    @ExceptionHandler(RentalItemAccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> handleRentalItemAccessDenied(
            RentalItemAccessDeniedException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.FORBIDDEN, "RENTAL_ITEM_ACCESS_DENIED", ex.getMessage(), request);
    }

    @ExceptionHandler(RentalItemValidationException.class)
    public ResponseEntity<ApiErrorResponse> handleRentalItemValidation(
            RentalItemValidationException ex,
            HttpServletRequest request
    ) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ApiErrorResponse.withFieldErrors(
                        HttpStatus.BAD_REQUEST.value(),
                        HttpStatus.BAD_REQUEST.name(),
                        "VALIDATION_ERROR",
                        ex.getMessage(),
                        request.getRequestURI(),
                        ex.getFieldErrors()
                ));
    }

    @ExceptionHandler(MarketplaceItemNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleMarketplaceItemNotFound(
            MarketplaceItemNotFoundException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.NOT_FOUND, "MARKETPLACE_ITEM_NOT_FOUND", ex.getMessage(), request);
    }

    @ExceptionHandler(MarketplaceValidationException.class)
    public ResponseEntity<ApiErrorResponse> handleMarketplaceValidation(
            MarketplaceValidationException ex,
            HttpServletRequest request
    ) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ApiErrorResponse.withFieldErrors(
                        HttpStatus.BAD_REQUEST.value(),
                        HttpStatus.BAD_REQUEST.name(),
                        "VALIDATION_ERROR",
                        ex.getMessage(),
                        request.getRequestURI(),
                        ex.getFieldErrors()
                ));
    }

    @ExceptionHandler(ReservationNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleReservationNotFound(
            ReservationNotFoundException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.NOT_FOUND, "RESERVATION_NOT_FOUND", ex.getMessage(), request);
    }

    @ExceptionHandler(ReservationAccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> handleReservationAccessDenied(
            ReservationAccessDeniedException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.FORBIDDEN, "RESERVATION_ACCESS_DENIED", ex.getMessage(), request);
    }

    @ExceptionHandler(ReservationValidationException.class)
    public ResponseEntity<ApiErrorResponse> handleReservationValidation(
            ReservationValidationException ex,
            HttpServletRequest request
    ) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ApiErrorResponse.withFieldErrors(
                        HttpStatus.BAD_REQUEST.value(),
                        HttpStatus.BAD_REQUEST.name(),
                        "VALIDATION_ERROR",
                        ex.getMessage(),
                        request.getRequestURI(),
                        ex.getFieldErrors()
                ));
    }

    @ExceptionHandler(InsufficientAvailabilityException.class)
    public ResponseEntity<ApiErrorResponse> handleInsufficientAvailability(
            InsufficientAvailabilityException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.CONFLICT, "INSUFFICIENT_AVAILABILITY", ex.getMessage(), request);
    }

    @ExceptionHandler(InvalidReservationTransitionException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidReservationTransition(
            InvalidReservationTransitionException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.CONFLICT, "INVALID_RESERVATION_TRANSITION", ex.getMessage(), request);
    }

    @ExceptionHandler(InspectionNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleInspectionNotFound(
            InspectionNotFoundException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.NOT_FOUND, "INSPECTION_NOT_FOUND", ex.getMessage(), request);
    }

    @ExceptionHandler(InspectionAccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> handleInspectionAccessDenied(
            InspectionAccessDeniedException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.FORBIDDEN, "INSPECTION_ACCESS_DENIED", ex.getMessage(), request);
    }

    @ExceptionHandler(InspectionValidationException.class)
    public ResponseEntity<ApiErrorResponse> handleInspectionValidation(
            InspectionValidationException ex,
            HttpServletRequest request
    ) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ApiErrorResponse.withFieldErrors(
                        HttpStatus.BAD_REQUEST.value(),
                        HttpStatus.BAD_REQUEST.name(),
                        "VALIDATION_ERROR",
                        ex.getMessage(),
                        request.getRequestURI(),
                        ex.getFieldErrors()
                ));
    }

    @ExceptionHandler(DuplicateInspectionException.class)
    public ResponseEntity<ApiErrorResponse> handleDuplicateInspection(
            DuplicateInspectionException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.CONFLICT, "DUPLICATE_INSPECTION", ex.getMessage(), request);
    }

    @ExceptionHandler(DuplicateAcknowledgementException.class)
    public ResponseEntity<ApiErrorResponse> handleDuplicateAcknowledgement(
            DuplicateAcknowledgementException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.CONFLICT, "DUPLICATE_ACKNOWLEDGEMENT", ex.getMessage(), request);
    }

    @ExceptionHandler(InvalidInspectionTransitionException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidInspectionTransition(
            InvalidInspectionTransitionException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.CONFLICT, "INVALID_INSPECTION_TRANSITION", ex.getMessage(), request);
    }

    @ExceptionHandler(PricingRuleNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handlePricingRuleNotFound(
            PricingRuleNotFoundException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.NOT_FOUND, "PRICING_RULE_NOT_FOUND", ex.getMessage(), request);
    }

    @ExceptionHandler(SettlementNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleSettlementNotFound(
            SettlementNotFoundException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.NOT_FOUND, "SETTLEMENT_NOT_FOUND", ex.getMessage(), request);
    }

    @ExceptionHandler(PricingAccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> handlePricingAccessDenied(
            PricingAccessDeniedException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.FORBIDDEN, "PRICING_ACCESS_DENIED", ex.getMessage(), request);
    }

    @ExceptionHandler(PricingValidationException.class)
    public ResponseEntity<ApiErrorResponse> handlePricingValidation(
            PricingValidationException ex,
            HttpServletRequest request
    ) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ApiErrorResponse.withFieldErrors(
                        HttpStatus.BAD_REQUEST.value(),
                        HttpStatus.BAD_REQUEST.name(),
                        "VALIDATION_ERROR",
                        ex.getMessage(),
                        request.getRequestURI(),
                        ex.getFieldErrors()
                ));
    }

    @ExceptionHandler(SettlementConflictException.class)
    public ResponseEntity<ApiErrorResponse> handleSettlementConflict(
            SettlementConflictException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.CONFLICT, "SETTLEMENT_CONFLICT", ex.getMessage(), request);
    }

    @ExceptionHandler(PaymentNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handlePaymentNotFound(
            PaymentNotFoundException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.NOT_FOUND, "PAYMENT_NOT_FOUND", ex.getMessage(), request);
    }

    @ExceptionHandler(PaymentAccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> handlePaymentAccessDenied(
            PaymentAccessDeniedException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.FORBIDDEN, "PAYMENT_ACCESS_DENIED", ex.getMessage(), request);
    }

    @ExceptionHandler(PaymentValidationException.class)
    public ResponseEntity<ApiErrorResponse> handlePaymentValidation(
            PaymentValidationException ex,
            HttpServletRequest request
    ) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ApiErrorResponse.withFieldErrors(
                        HttpStatus.BAD_REQUEST.value(),
                        HttpStatus.BAD_REQUEST.name(),
                        "VALIDATION_ERROR",
                        ex.getMessage(),
                        request.getRequestURI(),
                        ex.getFieldErrors()
                ));
    }

    @ExceptionHandler(PaymentConflictException.class)
    public ResponseEntity<ApiErrorResponse> handlePaymentConflict(
            PaymentConflictException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.CONFLICT, "PAYMENT_CONFLICT", ex.getMessage(), request);
    }

    @ExceptionHandler(PaymentGatewayConfigurationException.class)
    public ResponseEntity<ApiErrorResponse> handlePaymentGatewayConfiguration(
            PaymentGatewayConfigurationException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.SERVICE_UNAVAILABLE, "PAYMENT_GATEWAY_NOT_CONFIGURED", ex.getMessage(), request);
    }

    @ExceptionHandler(PaymentCallbackRejectedException.class)
    public ResponseEntity<ApiErrorResponse> handlePaymentCallbackRejected(
            PaymentCallbackRejectedException ex,
            HttpServletRequest request
    ) {
        return build(ex.getStatus(), ex.getErrorCode(), ex.getMessage(), request);
    }

    @ExceptionHandler(RelocationSubmissionNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleRelocationSubmissionNotFound(
            RelocationSubmissionNotFoundException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.NOT_FOUND, "RELOCATION_SUBMISSION_NOT_FOUND", ex.getMessage(), request);
    }

    @ExceptionHandler(RelocationOfferNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleRelocationOfferNotFound(
            RelocationOfferNotFoundException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.NOT_FOUND, "RELOCATION_OFFER_NOT_FOUND", ex.getMessage(), request);
    }

    @ExceptionHandler(RelocationImageNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleRelocationImageNotFound(
            RelocationImageNotFoundException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.NOT_FOUND, "RELOCATION_IMAGE_NOT_FOUND", ex.getMessage(), request);
    }

    @ExceptionHandler(RelocationAccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> handleRelocationAccessDenied(
            RelocationAccessDeniedException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.FORBIDDEN, "RELOCATION_ACCESS_DENIED", ex.getMessage(), request);
    }

    @ExceptionHandler(RelocationValidationException.class)
    public ResponseEntity<ApiErrorResponse> handleRelocationValidation(
            RelocationValidationException ex,
            HttpServletRequest request
    ) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ApiErrorResponse.withFieldErrors(
                        HttpStatus.BAD_REQUEST.value(),
                        HttpStatus.BAD_REQUEST.name(),
                        "VALIDATION_ERROR",
                        ex.getMessage(),
                        request.getRequestURI(),
                        ex.getFieldErrors()
                ));
    }

    @ExceptionHandler(RelocationConflictException.class)
    public ResponseEntity<ApiErrorResponse> handleRelocationConflict(
            RelocationConflictException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.CONFLICT, "RELOCATION_CONFLICT", ex.getMessage(), request);
    }

    @ExceptionHandler(AdminNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleAdminNotFound(
            AdminNotFoundException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.NOT_FOUND, "ADMIN_RESOURCE_NOT_FOUND", ex.getMessage(), request);
    }

    @ExceptionHandler(AdminAccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> handleAdminAccessDenied(
            AdminAccessDeniedException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.FORBIDDEN, "ADMIN_ACCESS_DENIED", ex.getMessage(), request);
    }

    @ExceptionHandler(AdminValidationException.class)
    public ResponseEntity<ApiErrorResponse> handleAdminValidation(
            AdminValidationException ex,
            HttpServletRequest request
    ) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ApiErrorResponse.withFieldErrors(
                        HttpStatus.BAD_REQUEST.value(),
                        HttpStatus.BAD_REQUEST.name(),
                        "VALIDATION_ERROR",
                        ex.getMessage(),
                        request.getRequestURI(),
                        ex.getFieldErrors()
                ));
    }

    @ExceptionHandler(AdminConflictException.class)
    public ResponseEntity<ApiErrorResponse> handleAdminConflict(
            AdminConflictException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.CONFLICT, "ADMIN_CONFLICT", ex.getMessage(), request);
    }

    @ExceptionHandler(NotificationNotFoundException.class)
    public ResponseEntity<ApiErrorResponse> handleNotificationNotFound(
            NotificationNotFoundException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.NOT_FOUND, "NOTIFICATION_NOT_FOUND", ex.getMessage(), request);
    }

    @ExceptionHandler(NotificationAccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> handleNotificationAccessDenied(
            NotificationAccessDeniedException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.FORBIDDEN, "NOTIFICATION_ACCESS_DENIED", ex.getMessage(), request);
    }

    @ExceptionHandler(NotificationValidationException.class)
    public ResponseEntity<ApiErrorResponse> handleNotificationValidation(
            NotificationValidationException ex,
            HttpServletRequest request
    ) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ApiErrorResponse.withFieldErrors(
                        HttpStatus.BAD_REQUEST.value(),
                        HttpStatus.BAD_REQUEST.name(),
                        "VALIDATION_ERROR",
                        ex.getMessage(),
                        request.getRequestURI(),
                        ex.getFieldErrors()
                ));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiErrorResponse> handleMissingParam(
            MissingServletRequestParameterException ex,
            HttpServletRequest request
    ) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(ApiErrorResponse.withFieldErrors(
                        HttpStatus.BAD_REQUEST.value(),
                        HttpStatus.BAD_REQUEST.name(),
                        "VALIDATION_ERROR",
                        "Required parameter '" + ex.getParameterName() + "' is missing.",
                        request.getRequestURI(),
                        Map.of(ex.getParameterName(), "This parameter is required.")
                ));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiErrorResponse> handleMaxUploadSize(
            MaxUploadSizeExceededException ex,
            HttpServletRequest request
    ) {
        return build(
                HttpStatus.PAYLOAD_TOO_LARGE,
                "FILE_TOO_LARGE",
                "Uploaded file exceeds the maximum allowed size.",
                request
        );
    }

    @ExceptionHandler(StorageException.class)
    public ResponseEntity<ApiErrorResponse> handleStorageException(
            StorageException ex,
            HttpServletRequest request
    ) {
        return build(HttpStatus.BAD_GATEWAY, "STORAGE_ERROR", ex.getMessage(), request);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiErrorResponse> handleTypeMismatch(
            MethodArgumentTypeMismatchException ex,
            HttpServletRequest request
    ) {
        return build(
                HttpStatus.BAD_REQUEST,
                "INVALID_PARAMETER",
                "Invalid value for parameter '" + ex.getName() + "'.",
                request
        );
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiErrorResponse> handleAccessDenied(
            AccessDeniedException ex,
            HttpServletRequest request
    ) {
        return build(
                HttpStatus.FORBIDDEN,
                "ACCESS_DENIED",
                "You do not have permission to access this resource.",
                request
        );
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> handleUnexpected(
            Exception ex,
            HttpServletRequest request
    ) {
        log.error("Unhandled exception on path {}", request.getRequestURI(), ex);
        return build(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "INTERNAL_ERROR",
                "An unexpected error occurred.",
                request
        );
    }

    private ResponseEntity<ApiErrorResponse> build(
            HttpStatus status,
            String code,
            String message,
            HttpServletRequest request
    ) {
        return ResponseEntity.status(status)
                .body(ApiErrorResponse.of(status.value(), status.name(), code, message, request.getRequestURI()));
    }
}
