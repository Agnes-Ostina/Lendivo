package lk.lendivo.admin.web;

import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.UUID;
import lk.lendivo.admin.service.AdminAuditService;
import lk.lendivo.admin.service.AdminPlatformService;
import lk.lendivo.admin.web.dto.AdminActionReasonRequest;
import lk.lendivo.admin.web.dto.AdminAuditLogResponse;
import lk.lendivo.admin.web.dto.AdminDashboardSummaryResponse;
import lk.lendivo.admin.web.dto.AdminListingDetailResponse;
import lk.lendivo.admin.web.dto.AdminListingSummaryResponse;
import lk.lendivo.admin.web.dto.AdminPageResponse;
import lk.lendivo.admin.web.dto.AdminPaymentSummaryResponse;
import lk.lendivo.admin.web.dto.AdminProviderDetailResponse;
import lk.lendivo.admin.web.dto.AdminProviderSummaryResponse;
import lk.lendivo.admin.web.dto.AdminReservationSummaryResponse;
import lk.lendivo.admin.web.dto.AdminUserDetailResponse;
import lk.lendivo.admin.web.dto.AdminUserSummaryResponse;
import lk.lendivo.admin.web.dto.UpdateUserAccountStatusRequest;
import lk.lendivo.identity.security.AuthenticatedUserPrincipal;
import lk.lendivo.identity.security.RoleAuthorization;
import lk.lendivo.payment.web.dto.PaymentTransactionResponse;
import lk.lendivo.reservation.web.dto.ReservationDetailResponse;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize(RoleAuthorization.HAS_ADMIN)
public class AdminController {

    private final AdminPlatformService adminPlatformService;
    private final AdminAuditService adminAuditService;

    public AdminController(
            AdminPlatformService adminPlatformService,
            AdminAuditService adminAuditService
    ) {
        this.adminPlatformService = adminPlatformService;
        this.adminAuditService = adminAuditService;
    }

    // ==================== DASHBOARD ====================

    @GetMapping("/dashboard/summary")
    public AdminDashboardSummaryResponse getDashboardSummary(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal
    ) {
        return adminPlatformService.getDashboardSummary(principal);
    }

    // ==================== USERS ====================

    @GetMapping("/users")
    public AdminPageResponse<AdminUserSummaryResponse> searchUsers(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String role,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size
    ) {
        return adminPlatformService.searchUsers(principal, search, role, status, page, size);
    }

    @GetMapping("/users/{userId}")
    public AdminUserDetailResponse getUserDetail(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID userId
    ) {
        return adminPlatformService.getUserDetail(principal, userId);
    }

    @PatchMapping("/users/{userId}/status")
    public AdminUserDetailResponse updateUserAccountStatus(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID userId,
            @Valid @RequestBody UpdateUserAccountStatusRequest request
    ) {
        return adminPlatformService.updateUserAccountStatus(principal, userId, request);
    }

    // ==================== PROVIDERS ====================

    @GetMapping("/providers")
    public AdminPageResponse<AdminProviderSummaryResponse> searchProviders(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String providerType,
            @RequestParam(required = false) String verificationStatus,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size
    ) {
        return adminPlatformService.searchProviders(
                principal, search, providerType, verificationStatus, page, size);
    }

    @GetMapping("/providers/{providerProfileId}")
    public AdminProviderDetailResponse getProviderDetail(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID providerProfileId
    ) {
        return adminPlatformService.getProviderDetail(principal, providerProfileId);
    }

    @PostMapping("/providers/{providerProfileId}/approve")
    public AdminProviderDetailResponse approveProvider(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID providerProfileId,
            @Valid @RequestBody(required = false) AdminActionReasonRequest request
    ) {
        return adminPlatformService.approveProvider(principal, providerProfileId, request);
    }

    @PostMapping("/providers/{providerProfileId}/reject")
    public AdminProviderDetailResponse rejectProvider(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID providerProfileId,
            @Valid @RequestBody AdminActionReasonRequest request
    ) {
        return adminPlatformService.rejectProvider(principal, providerProfileId, request);
    }

    // ==================== LISTINGS ====================

    @GetMapping("/listings")
    public AdminPageResponse<AdminListingSummaryResponse> searchListings(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) UUID providerProfileId,
            @RequestParam(required = false) UUID shopId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size
    ) {
        return adminPlatformService.searchListings(
                principal, search, categoryId, providerProfileId, shopId, status, page, size);
    }

    @GetMapping("/listings/{listingId}")
    public AdminListingDetailResponse getListingDetail(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID listingId
    ) {
        return adminPlatformService.getListingDetail(principal, listingId);
    }

    @PostMapping("/listings/{listingId}/deactivate")
    public AdminListingDetailResponse deactivateListing(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID listingId,
            @Valid @RequestBody AdminActionReasonRequest request
    ) {
        return adminPlatformService.deactivateListing(principal, listingId, request);
    }

    @PostMapping("/listings/{listingId}/reactivate")
    public AdminListingDetailResponse reactivateListing(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID listingId,
            @Valid @RequestBody(required = false) AdminActionReasonRequest request
    ) {
        return adminPlatformService.reactivateListing(principal, listingId, request);
    }

    // ==================== RESERVATIONS (READ-ONLY OVERVIEW) ====================

    @GetMapping("/reservations")
    public AdminPageResponse<AdminReservationSummaryResponse> searchReservations(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size
    ) {
        return adminPlatformService.searchReservations(
                principal, search, status, fromDate, toDate, page, size);
    }

    @GetMapping("/reservations/{reservationId}")
    public ReservationDetailResponse getReservationDetail(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID reservationId
    ) {
        return adminPlatformService.getReservationDetail(principal, reservationId);
    }

    // ==================== PAYMENTS (READ-ONLY OVERVIEW) ====================

    @GetMapping("/payments")
    public AdminPageResponse<AdminPaymentSummaryResponse> searchPayments(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String paymentMethod,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size
    ) {
        return adminPlatformService.searchPayments(
                principal, search, status, paymentMethod, fromDate, toDate, page, size);
    }

    @GetMapping("/payments/{paymentId}")
    public PaymentTransactionResponse getPaymentDetail(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID paymentId
    ) {
        return adminPlatformService.getPaymentDetail(principal, paymentId);
    }

    // ==================== AUDIT LOGS ====================

    @GetMapping("/audit-logs")
    public AdminPageResponse<AdminAuditLogResponse> searchAuditLogs(
            @RequestParam(required = false) UUID adminUserId,
            @RequestParam(required = false) String actionType,
            @RequestParam(required = false) String targetEntityType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size
    ) {
        return adminAuditService.searchAuditLogs(
                adminUserId, actionType, targetEntityType, fromDate, toDate, page, size);
    }
}
