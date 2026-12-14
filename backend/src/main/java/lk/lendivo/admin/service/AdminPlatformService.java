package lk.lendivo.admin.service;

import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import lk.lendivo.admin.domain.AdminActionType;
import lk.lendivo.admin.domain.AdminTargetEntityType;
import lk.lendivo.admin.exception.AdminAccessDeniedException;
import lk.lendivo.admin.exception.AdminConflictException;
import lk.lendivo.admin.exception.AdminNotFoundException;
import lk.lendivo.admin.exception.AdminValidationException;
import lk.lendivo.admin.web.dto.AdminActionReasonRequest;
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
import lk.lendivo.catalogue.domain.ConditionRecordType;
import lk.lendivo.catalogue.domain.ListingStatus;
import lk.lendivo.catalogue.domain.RentalItem;
import lk.lendivo.catalogue.domain.RentalItemCondition;
import lk.lendivo.catalogue.repository.RentalItemConditionRepository;
import lk.lendivo.catalogue.repository.RentalItemImageRepository;
import lk.lendivo.catalogue.repository.RentalItemRepository;
import lk.lendivo.catalogue.web.dto.RentalItemImageResponse;
import lk.lendivo.identity.domain.Role;
import lk.lendivo.identity.domain.RoleCode;
import lk.lendivo.identity.domain.User;
import lk.lendivo.identity.repository.UserRepository;
import lk.lendivo.identity.security.AuthenticatedUserPrincipal;
import lk.lendivo.payment.domain.PaymentMethod;
import lk.lendivo.payment.domain.PaymentStatus;
import lk.lendivo.payment.domain.PaymentTransaction;
import lk.lendivo.payment.repository.PaymentTransactionRepository;
import lk.lendivo.payment.service.PaymentWorkflowService;
import lk.lendivo.payment.web.dto.PaymentTransactionResponse;
import lk.lendivo.provider.domain.ProviderProfile;
import lk.lendivo.provider.domain.ProviderType;
import lk.lendivo.provider.domain.VerificationStatus;
import lk.lendivo.provider.repository.ProviderProfileRepository;
import lk.lendivo.reservation.domain.Reservation;
import lk.lendivo.reservation.domain.ReservationStatus;
import lk.lendivo.reservation.repository.ReservationRepository;
import lk.lendivo.reservation.service.ReservationService;
import lk.lendivo.reservation.web.dto.ReservationDetailResponse;
import lk.lendivo.notification.service.WorkflowNotificationPublisher;
import lk.lendivo.shop.repository.ShopRepository;
import lk.lendivo.storage.ObjectStorageService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminPlatformService {

    private static final int DEFAULT_PAGE = 0;
    private static final int DEFAULT_SIZE = 10;
    private static final int MAX_SIZE = 50;

    private final UserRepository userRepository;
    private final ProviderProfileRepository providerProfileRepository;
    private final ShopRepository shopRepository;
    private final RentalItemRepository rentalItemRepository;
    private final RentalItemConditionRepository conditionRepository;
    private final RentalItemImageRepository imageRepository;
    private final ReservationRepository reservationRepository;
    private final PaymentTransactionRepository paymentTransactionRepository;
    private final ReservationService reservationService;
    private final PaymentWorkflowService paymentWorkflowService;
    private final ObjectStorageService objectStorageService;
    private final AdminAuditService auditService;
    private final WorkflowNotificationPublisher notificationPublisher;

    public AdminPlatformService(
            UserRepository userRepository,
            ProviderProfileRepository providerProfileRepository,
            ShopRepository shopRepository,
            RentalItemRepository rentalItemRepository,
            RentalItemConditionRepository conditionRepository,
            RentalItemImageRepository imageRepository,
            ReservationRepository reservationRepository,
            PaymentTransactionRepository paymentTransactionRepository,
            ReservationService reservationService,
            PaymentWorkflowService paymentWorkflowService,
            ObjectStorageService objectStorageService,
            AdminAuditService auditService,
            WorkflowNotificationPublisher notificationPublisher
    ) {
        this.userRepository = userRepository;
        this.providerProfileRepository = providerProfileRepository;
        this.shopRepository = shopRepository;
        this.rentalItemRepository = rentalItemRepository;
        this.conditionRepository = conditionRepository;
        this.imageRepository = imageRepository;
        this.reservationRepository = reservationRepository;
        this.paymentTransactionRepository = paymentTransactionRepository;
        this.reservationService = reservationService;
        this.paymentWorkflowService = paymentWorkflowService;
        this.objectStorageService = objectStorageService;
        this.auditService = auditService;
        this.notificationPublisher = notificationPublisher;
    }

    // ==================== DASHBOARD SUMMARY ====================

    @Transactional(readOnly = true)
    public AdminDashboardSummaryResponse getDashboardSummary(AuthenticatedUserPrincipal principal) {
        requireActiveAdmin(principal);

        long totalUsers = userRepository.count();
        long activeUsers = userRepository.countByAccountStatusIgnoreCase(User.STATUS_ACTIVE);
        long disabledUsers = userRepository.countByAccountStatusIgnoreCase(User.STATUS_DISABLED);

        Map<String, Long> usersByRole = new LinkedHashMap<>();
        for (RoleCode role : RoleCode.values()) {
            usersByRole.put(role.name(), userRepository.countByRoleCode(role));
        }

        long totalProviders = providerProfileRepository.count();
        long pendingProviders = providerProfileRepository.countByVerificationStatus(VerificationStatus.PENDING);
        long approvedProviders = providerProfileRepository.countByVerificationStatus(VerificationStatus.APPROVED);
        long rejectedProviders = providerProfileRepository.countByVerificationStatus(VerificationStatus.REJECTED);
        long notRequiredProviders = providerProfileRepository.countByVerificationStatus(VerificationStatus.NOT_REQUIRED);

        long totalListings = rentalItemRepository.count();
        long publishedListings = rentalItemRepository.countByListingStatus(ListingStatus.PUBLISHED);
        long draftListings = rentalItemRepository.countByListingStatus(ListingStatus.DRAFT);
        long unpublishedListings = rentalItemRepository.countByListingStatus(ListingStatus.UNPUBLISHED);
        long deactivatedListings = rentalItemRepository.countByListingStatus(ListingStatus.DEACTIVATED);

        long totalReservations = reservationRepository.count();
        Map<String, Long> reservationsByStatus = new LinkedHashMap<>();
        for (ReservationStatus st : ReservationStatus.values()) {
            reservationsByStatus.put(st.name(), reservationRepository.countByStatus(st));
        }

        long totalPayments = paymentTransactionRepository.count();
        Map<String, Long> paymentsByStatus = new LinkedHashMap<>();
        for (PaymentStatus st : PaymentStatus.values()) {
            paymentsByStatus.put(st.name(), paymentTransactionRepository.countByStatus(st));
        }

        return new AdminDashboardSummaryResponse(
                totalUsers,
                activeUsers,
                disabledUsers,
                usersByRole,
                totalProviders,
                pendingProviders,
                approvedProviders,
                rejectedProviders,
                notRequiredProviders,
                totalListings,
                publishedListings,
                draftListings,
                unpublishedListings,
                deactivatedListings,
                totalReservations,
                reservationsByStatus,
                totalPayments,
                paymentsByStatus,
                auditService.getRecentAuditLogs()
        );
    }

    // ==================== USER MANAGEMENT ====================

    @Transactional(readOnly = true)
    public AdminPageResponse<AdminUserSummaryResponse> searchUsers(
            AuthenticatedUserPrincipal principal,
            String search,
            String rawRole,
            String rawStatus,
            Integer rawPage,
            Integer rawSize
    ) {
        requireActiveAdmin(principal);
        RoleCode roleFilter = parseOptionalRole(rawRole);
        String statusFilter = parseOptionalAccountStatus(rawStatus);
        PageRequest pageable = buildPageable(rawPage, rawSize);

        Specification<User> spec = (root, query, cb) -> {
            if (query != null) {
                query.distinct(true);
            }
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("fullName")), pattern),
                        cb.like(cb.lower(root.get("email")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("phoneNumber"), "")), pattern)
                ));
            }
            if (roleFilter != null) {
                Join<User, Role> roleJoin = root.join("roles", JoinType.INNER);
                predicates.add(cb.equal(roleJoin.get("roleCode"), roleFilter));
            }
            if (statusFilter != null) {
                predicates.add(cb.equal(cb.upper(root.get("accountStatus")), statusFilter));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<AdminUserSummaryResponse> page = userRepository.findAll(spec, pageable)
                .map(AdminUserSummaryResponse::from);
        return AdminPageResponse.from(page);
    }

    @Transactional(readOnly = true)
    public AdminUserDetailResponse getUserDetail(AuthenticatedUserPrincipal principal, UUID userId) {
        requireActiveAdmin(principal);
        User user = userRepository.findWithRolesById(userId)
                .orElseThrow(() -> new AdminNotFoundException("User account was not found."));
        long reservationCount = reservationRepository.countByCustomerId(user.getId());
        long paymentCount = paymentTransactionRepository.countByCustomerId(user.getId());
        List<AdminProviderSummaryResponse> profiles = providerProfileRepository
                .findAllByUserIdOrderByCreatedAtAsc(user.getId())
                .stream()
                .map(AdminProviderSummaryResponse::from)
                .toList();
        return AdminUserDetailResponse.from(user, reservationCount, paymentCount, profiles);
    }

    @Transactional
    public AdminUserDetailResponse updateUserAccountStatus(
            AuthenticatedUserPrincipal principal,
            UUID targetUserId,
            UpdateUserAccountStatusRequest request
    ) {
        User admin = requireActiveAdmin(principal);

        String targetStatus = parseRequiredAccountStatus(request.targetStatus());
        String reason = normalizeOptional(request.reason());

        if (User.STATUS_DISABLED.equals(targetStatus) && reason == null) {
            throw new AdminValidationException(
                    "A clear reason is required when disabling a user account.",
                    Map.of("reason", "Provide a reason for disabling this account.")
            );
        }

        if (admin.getId().equals(targetUserId) && User.STATUS_DISABLED.equals(targetStatus)) {
            throw new AdminConflictException("Administrators cannot disable their own account.");
        }

        userRepository.findByIdForUpdate(targetUserId)
                .orElseThrow(() -> new AdminNotFoundException("User account was not found."));
        User target = userRepository.findWithRolesById(targetUserId)
                .orElseThrow(() -> new AdminNotFoundException("User account was not found."));

        String previousStatus = target.getAccountStatus();
        if (previousStatus.equalsIgnoreCase(targetStatus)) {
            throw new AdminConflictException(
                    "User account is already in status " + targetStatus + ".");
        }

        AdminActionType actionType;
        if (User.STATUS_DISABLED.equals(targetStatus)) {
            target.disable();
            actionType = AdminActionType.ACCOUNT_DISABLED;
        } else {
            target.reactivate();
            actionType = AdminActionType.ACCOUNT_REACTIVATED;
        }

        User saved = userRepository.saveAndFlush(target);
        auditService.recordAction(
                admin,
                actionType,
                AdminTargetEntityType.USER,
                saved.getId(),
                previousStatus,
                saved.getAccountStatus(),
                reason,
                (actionType == AdminActionType.ACCOUNT_DISABLED ? "Disabled" : "Reactivated")
                        + " account " + saved.getEmail()
        );

        long reservationCount = reservationRepository.countByCustomerId(saved.getId());
        long paymentCount = paymentTransactionRepository.countByCustomerId(saved.getId());
        List<AdminProviderSummaryResponse> profiles = providerProfileRepository
                .findAllByUserIdOrderByCreatedAtAsc(saved.getId())
                .stream()
                .map(AdminProviderSummaryResponse::from)
                .toList();
        return AdminUserDetailResponse.from(saved, reservationCount, paymentCount, profiles);
    }

    // ==================== PROVIDER VERIFICATION MANAGEMENT ====================

    @Transactional(readOnly = true)
    public AdminPageResponse<AdminProviderSummaryResponse> searchProviders(
            AuthenticatedUserPrincipal principal,
            String search,
            String rawProviderType,
            String rawVerificationStatus,
            Integer rawPage,
            Integer rawSize
    ) {
        requireActiveAdmin(principal);
        ProviderType typeFilter = parseOptionalProviderType(rawProviderType);
        VerificationStatus statusFilter = parseOptionalVerificationStatus(rawVerificationStatus);
        PageRequest pageable = buildPageable(rawPage, rawSize);

        Specification<ProviderProfile> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("displayName")), pattern),
                        cb.like(cb.lower(root.get("contactEmail")), pattern),
                        cb.like(cb.lower(root.get("city")), pattern),
                        cb.like(cb.lower(root.get("user").get("fullName")), pattern),
                        cb.like(cb.lower(root.get("user").get("email")), pattern)
                ));
            }
            if (typeFilter != null) {
                predicates.add(cb.equal(root.get("providerType"), typeFilter));
            }
            if (statusFilter != null) {
                predicates.add(cb.equal(root.get("verificationStatus"), statusFilter));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<AdminProviderSummaryResponse> page = providerProfileRepository.findAll(spec, pageable)
                .map(AdminProviderSummaryResponse::from);
        return AdminPageResponse.from(page);
    }

    @Transactional(readOnly = true)
    public AdminProviderDetailResponse getProviderDetail(
            AuthenticatedUserPrincipal principal,
            UUID providerProfileId
    ) {
        requireActiveAdmin(principal);
        ProviderProfile profile = providerProfileRepository.findWithUserById(providerProfileId)
                .orElseThrow(() -> new AdminNotFoundException("Provider profile was not found."));
        int shopCount = shopRepository.findAllByProviderProfileIdOrderByCreatedAtDesc(profile.getId()).size();
        return AdminProviderDetailResponse.from(profile, shopCount);
    }

    @Transactional
    public AdminProviderDetailResponse approveProvider(
            AuthenticatedUserPrincipal principal,
            UUID providerProfileId,
            AdminActionReasonRequest request
    ) {
        User admin = requireActiveAdmin(principal);

        providerProfileRepository.findByIdForUpdate(providerProfileId)
                .orElseThrow(() -> new AdminNotFoundException("Provider profile was not found."));
        ProviderProfile profile = providerProfileRepository.findWithUserById(providerProfileId)
                .orElseThrow(() -> new AdminNotFoundException("Provider profile was not found."));

        if (!profile.getProviderType().requiresAdminReview()
                || profile.getVerificationStatus() == VerificationStatus.NOT_REQUIRED) {
            throw new AdminConflictException(
                    "Provider type " + profile.getProviderType() + " does not require admin verification approval.");
        }
        if (profile.getVerificationStatus() != VerificationStatus.PENDING) {
            throw new AdminConflictException(
                    "Only PENDING providers can be approved (current status: " + profile.getVerificationStatus() + ").");
        }

        String previousStatus = profile.getVerificationStatus().name();
        String note = request == null ? null : normalizeOptional(request.reason());
        profile.approveVerification(admin, note);
        ProviderProfile saved = providerProfileRepository.saveAndFlush(profile);

        auditService.recordAction(
                admin,
                AdminActionType.PROVIDER_APPROVED,
                AdminTargetEntityType.PROVIDER_PROFILE,
                saved.getId(),
                previousStatus,
                saved.getVerificationStatus().name(),
                note,
                "Approved " + saved.getProviderType() + " provider \"" + saved.getDisplayName() + "\""
        );

        notificationPublisher.notifyProviderApproved(saved, note);

        int shopCount = shopRepository.findAllByProviderProfileIdOrderByCreatedAtDesc(saved.getId()).size();
        return AdminProviderDetailResponse.from(saved, shopCount);
    }

    @Transactional
    public AdminProviderDetailResponse rejectProvider(
            AuthenticatedUserPrincipal principal,
            UUID providerProfileId,
            AdminActionReasonRequest request
    ) {
        User admin = requireActiveAdmin(principal);
        String reason = request == null ? null : normalizeOptional(request.reason());
        if (reason == null) {
            throw new AdminValidationException(
                    "A rejection reason is required.",
                    Map.of("reason", "Provide a clear reason when rejecting a provider profile.")
            );
        }

        providerProfileRepository.findByIdForUpdate(providerProfileId)
                .orElseThrow(() -> new AdminNotFoundException("Provider profile was not found."));
        ProviderProfile profile = providerProfileRepository.findWithUserById(providerProfileId)
                .orElseThrow(() -> new AdminNotFoundException("Provider profile was not found."));

        if (!profile.getProviderType().requiresAdminReview()
                || profile.getVerificationStatus() == VerificationStatus.NOT_REQUIRED) {
            throw new AdminConflictException(
                    "Provider type " + profile.getProviderType() + " does not participate in admin verification review.");
        }
        if (profile.getVerificationStatus() != VerificationStatus.PENDING) {
            throw new AdminConflictException(
                    "Only PENDING providers can be rejected (current status: " + profile.getVerificationStatus() + ").");
        }

        String previousStatus = profile.getVerificationStatus().name();
        profile.rejectVerification(admin, reason);
        ProviderProfile saved = providerProfileRepository.saveAndFlush(profile);

        auditService.recordAction(
                admin,
                AdminActionType.PROVIDER_REJECTED,
                AdminTargetEntityType.PROVIDER_PROFILE,
                saved.getId(),
                previousStatus,
                saved.getVerificationStatus().name(),
                reason,
                "Rejected " + saved.getProviderType() + " provider \"" + saved.getDisplayName() + "\""
        );

        notificationPublisher.notifyProviderRejected(saved, reason);

        int shopCount = shopRepository.findAllByProviderProfileIdOrderByCreatedAtDesc(saved.getId()).size();
        return AdminProviderDetailResponse.from(saved, shopCount);
    }

    // ==================== LISTING MODERATION ====================

    @Transactional(readOnly = true)
    public AdminPageResponse<AdminListingSummaryResponse> searchListings(
            AuthenticatedUserPrincipal principal,
            String search,
            Long categoryId,
            UUID providerProfileId,
            UUID shopId,
            String rawStatus,
            Integer rawPage,
            Integer rawSize
    ) {
        requireActiveAdmin(principal);
        ListingStatus statusFilter = parseOptionalListingStatus(rawStatus);
        PageRequest pageable = buildPageable(rawPage, rawSize);

        Specification<RentalItem> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern),
                        cb.like(cb.lower(root.get("description")), pattern)
                ));
            }
            if (categoryId != null) {
                predicates.add(cb.equal(root.get("category").get("id"), categoryId));
            }
            if (shopId != null) {
                predicates.add(cb.equal(root.get("shop").get("id"), shopId));
            }
            if (providerProfileId != null) {
                var shopJoin = root.join("shop", JoinType.LEFT);
                predicates.add(cb.or(
                        cb.equal(root.get("providerProfile").get("id"), providerProfileId),
                        cb.equal(shopJoin.get("providerProfile").get("id"), providerProfileId)
                ));
            }
            if (statusFilter != null) {
                predicates.add(cb.equal(root.get("listingStatus"), statusFilter));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<AdminListingSummaryResponse> page = rentalItemRepository.findAll(spec, pageable)
                .map(AdminListingSummaryResponse::from);
        return AdminPageResponse.from(page);
    }

    @Transactional(readOnly = true)
    public AdminListingDetailResponse getListingDetail(AuthenticatedUserPrincipal principal, UUID listingId) {
        requireActiveAdmin(principal);
        RentalItem item = rentalItemRepository.findWithDetailsById(listingId)
                .orElseThrow(() -> new AdminNotFoundException("Rental listing was not found."));
        return toListingDetail(item);
    }

    @Transactional
    public AdminListingDetailResponse deactivateListing(
            AuthenticatedUserPrincipal principal,
            UUID listingId,
            AdminActionReasonRequest request
    ) {
        User admin = requireActiveAdmin(principal);
        String reason = request == null ? null : normalizeOptional(request.reason());
        if (reason == null) {
            throw new AdminValidationException(
                    "A moderation reason is required to deactivate a listing.",
                    Map.of("reason", "Provide a clear reason for deactivating this listing.")
            );
        }

        rentalItemRepository.findByIdForUpdate(listingId)
                .orElseThrow(() -> new AdminNotFoundException("Rental listing was not found."));
        RentalItem item = rentalItemRepository.findWithDetailsById(listingId)
                .orElseThrow(() -> new AdminNotFoundException("Rental listing was not found."));

        if (item.getListingStatus() == ListingStatus.DEACTIVATED) {
            throw new AdminConflictException("Listing is already deactivated.");
        }

        String previousStatus = item.getListingStatus().name();
        item.deactivateByAdmin(admin, reason);
        RentalItem saved = rentalItemRepository.saveAndFlush(item);

        auditService.recordAction(
                admin,
                AdminActionType.LISTING_DEACTIVATED,
                AdminTargetEntityType.RENTAL_ITEM,
                saved.getId(),
                previousStatus,
                saved.getListingStatus().name(),
                reason,
                "Deactivated listing \"" + saved.getName() + "\""
        );

        return toListingDetail(saved);
    }

    @Transactional
    public AdminListingDetailResponse reactivateListing(
            AuthenticatedUserPrincipal principal,
            UUID listingId,
            AdminActionReasonRequest request
    ) {
        User admin = requireActiveAdmin(principal);

        rentalItemRepository.findByIdForUpdate(listingId)
                .orElseThrow(() -> new AdminNotFoundException("Rental listing was not found."));
        RentalItem item = rentalItemRepository.findWithDetailsById(listingId)
                .orElseThrow(() -> new AdminNotFoundException("Rental listing was not found."));

        if (item.getListingStatus() != ListingStatus.DEACTIVATED) {
            throw new AdminConflictException(
                    "Only DEACTIVATED listings can be reactivated by an administrator (current status: "
                            + item.getListingStatus() + ").");
        }

        String previousStatus = item.getListingStatus().name();
        String note = request == null ? null : normalizeOptional(request.reason());
        item.reactivateByAdmin(admin, note);
        RentalItem saved = rentalItemRepository.saveAndFlush(item);

        auditService.recordAction(
                admin,
                AdminActionType.LISTING_REACTIVATED,
                AdminTargetEntityType.RENTAL_ITEM,
                saved.getId(),
                previousStatus,
                saved.getListingStatus().name(),
                note,
                "Reactivated listing \"" + saved.getName() + "\" to UNPUBLISHED"
        );

        return toListingDetail(saved);
    }

    // ==================== RESERVATION & PAYMENT OVERVIEW (READ-ONLY) ====================

    @Transactional(readOnly = true)
    public AdminPageResponse<AdminReservationSummaryResponse> searchReservations(
            AuthenticatedUserPrincipal principal,
            String search,
            String rawStatus,
            LocalDate fromDate,
            LocalDate toDate,
            Integer rawPage,
            Integer rawSize
    ) {
        requireActiveAdmin(principal);
        ReservationStatus statusFilter = parseOptionalReservationStatus(rawStatus);
        validateDateRange(fromDate, toDate);
        PageRequest pageable = buildPageable(rawPage, rawSize);

        Specification<Reservation> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("reservationReference")), pattern),
                        cb.like(cb.lower(root.get("customer").get("fullName")), pattern),
                        cb.like(cb.lower(root.get("customer").get("email")), pattern),
                        cb.like(cb.lower(root.get("providerProfile").get("displayName")), pattern)
                ));
            }
            if (statusFilter != null) {
                predicates.add(cb.equal(root.get("status"), statusFilter));
            }
            if (fromDate != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("startDate"), fromDate));
            }
            if (toDate != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("endDate"), toDate));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<AdminReservationSummaryResponse> page = reservationRepository.findAll(spec, pageable)
                .map(AdminReservationSummaryResponse::from);
        return AdminPageResponse.from(page);
    }

    @Transactional(readOnly = true)
    public ReservationDetailResponse getReservationDetail(
            AuthenticatedUserPrincipal principal,
            UUID reservationId
    ) {
        requireActiveAdmin(principal);
        return reservationService.getReservationDetail(principal, reservationId);
    }

    @Transactional(readOnly = true)
    public AdminPageResponse<AdminPaymentSummaryResponse> searchPayments(
            AuthenticatedUserPrincipal principal,
            String search,
            String rawStatus,
            String rawPaymentMethod,
            LocalDate fromDate,
            LocalDate toDate,
            Integer rawPage,
            Integer rawSize
    ) {
        requireActiveAdmin(principal);
        PaymentStatus statusFilter = parseOptionalPaymentStatus(rawStatus);
        PaymentMethod methodFilter = parseOptionalPaymentMethod(rawPaymentMethod);
        validateDateRange(fromDate, toDate);
        PageRequest pageable = buildPageable(rawPage, rawSize);

        Specification<PaymentTransaction> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("internalReference")), pattern),
                        cb.like(cb.lower(cb.coalesce(root.get("externalGatewayReference"), "")), pattern),
                        cb.like(cb.lower(root.get("reservation").get("reservationReference")), pattern),
                        cb.like(cb.lower(root.get("customer").get("fullName")), pattern)
                ));
            }
            if (statusFilter != null) {
                predicates.add(cb.equal(root.get("status"), statusFilter));
            }
            if (methodFilter != null) {
                predicates.add(cb.equal(root.get("paymentMethod"), methodFilter));
            }
            if (fromDate != null) {
                Instant start = fromDate.atStartOfDay(ZoneOffset.UTC).toInstant();
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), start));
            }
            if (toDate != null) {
                Instant endExclusive = toDate.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
                predicates.add(cb.lessThan(root.get("createdAt"), endExclusive));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };

        Page<AdminPaymentSummaryResponse> page = paymentTransactionRepository.findAll(spec, pageable)
                .map(AdminPaymentSummaryResponse::from);
        return AdminPageResponse.from(page);
    }

    @Transactional(readOnly = true)
    public PaymentTransactionResponse getPaymentDetail(
            AuthenticatedUserPrincipal principal,
            UUID paymentId
    ) {
        requireActiveAdmin(principal);
        return paymentWorkflowService.getTransaction(principal, paymentId);
    }

    // ==================== HELPERS ====================

    private AdminListingDetailResponse toListingDetail(RentalItem item) {
        RentalItemCondition condition = conditionRepository
                .findByRentalItemIdAndRecordType(item.getId(), ConditionRecordType.BASELINE)
                .orElse(null);
        List<RentalItemImageResponse> images = imageRepository
                .findAllByRentalItemIdOrderBySortOrderAscUploadedAtAsc(item.getId())
                .stream()
                .map(img -> RentalItemImageResponse.from(
                        img,
                        objectStorageService.generatePresignedGetUrl(img.getObjectKey())
                ))
                .toList();
        return AdminListingDetailResponse.from(item, condition, images);
    }

    private User requireActiveAdmin(AuthenticatedUserPrincipal principal) {
        if (principal == null || !principal.roles().contains(RoleCode.ADMIN)) {
            throw new AdminAccessDeniedException("Administrator privileges are required.");
        }
        User admin = userRepository.findWithRolesById(principal.userId())
                .orElseThrow(() -> new AdminAccessDeniedException("Administrator account is not active."));
        if (!admin.isActive()) {
            throw new AdminAccessDeniedException("Disabled administrator accounts cannot perform platform actions.");
        }
        return admin;
    }

    private static PageRequest buildPageable(Integer rawPage, Integer rawSize) {
        int page = rawPage == null ? DEFAULT_PAGE : rawPage;
        int size = rawSize == null ? DEFAULT_SIZE : rawSize;
        if (page < 0) {
            throw new AdminValidationException("Invalid page number.", Map.of("page", "Page must be 0 or greater."));
        }
        if (size < 1 || size > MAX_SIZE) {
            throw new AdminValidationException(
                    "Invalid page size.",
                    Map.of("size", "Page size must be between 1 and " + MAX_SIZE + ".")
            );
        }
        return PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
    }

    private static void validateDateRange(LocalDate from, LocalDate to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new AdminValidationException(
                    "Invalid date range.",
                    Map.of("fromDate", "Start date must be on or before end date.")
            );
        }
    }

    private static RoleCode parseOptionalRole(String raw) {
        if (raw == null || raw.isBlank() || raw.equalsIgnoreCase("ALL")) return null;
        try {
            return RoleCode.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new AdminValidationException("Invalid role filter.", Map.of("role", "Unsupported role value."));
        }
    }

    private static String parseOptionalAccountStatus(String raw) {
        if (raw == null || raw.isBlank() || raw.equalsIgnoreCase("ALL")) return null;
        return parseRequiredAccountStatus(raw);
    }

    private static String parseRequiredAccountStatus(String raw) {
        String normalized = raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
        if (!User.STATUS_ACTIVE.equals(normalized) && !User.STATUS_DISABLED.equals(normalized)) {
            throw new AdminValidationException(
                    "Invalid account status.",
                    Map.of("targetStatus", "Account status must be ACTIVE or DISABLED.")
            );
        }
        return normalized;
    }

    private static ProviderType parseOptionalProviderType(String raw) {
        if (raw == null || raw.isBlank() || raw.equalsIgnoreCase("ALL")) return null;
        try {
            return ProviderType.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new AdminValidationException(
                    "Invalid providerType filter.",
                    Map.of("providerType", "Unsupported provider type.")
            );
        }
    }

    private static VerificationStatus parseOptionalVerificationStatus(String raw) {
        if (raw == null || raw.isBlank() || raw.equalsIgnoreCase("ALL")) return null;
        try {
            return VerificationStatus.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new AdminValidationException(
                    "Invalid verificationStatus filter.",
                    Map.of("verificationStatus", "Unsupported verification status.")
            );
        }
    }

    private static ListingStatus parseOptionalListingStatus(String raw) {
        if (raw == null || raw.isBlank() || raw.equalsIgnoreCase("ALL")) return null;
        try {
            return ListingStatus.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new AdminValidationException(
                    "Invalid listing status filter.",
                    Map.of("status", "Unsupported listing status.")
            );
        }
    }

    private static ReservationStatus parseOptionalReservationStatus(String raw) {
        if (raw == null || raw.isBlank() || raw.equalsIgnoreCase("ALL")) return null;
        try {
            return ReservationStatus.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new AdminValidationException(
                    "Invalid reservation status filter.",
                    Map.of("status", "Unsupported reservation status.")
            );
        }
    }

    private static PaymentStatus parseOptionalPaymentStatus(String raw) {
        if (raw == null || raw.isBlank() || raw.equalsIgnoreCase("ALL")) return null;
        try {
            return PaymentStatus.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new AdminValidationException(
                    "Invalid payment status filter.",
                    Map.of("status", "Unsupported payment status.")
            );
        }
    }

    private static PaymentMethod parseOptionalPaymentMethod(String raw) {
        if (raw == null || raw.isBlank() || raw.equalsIgnoreCase("ALL")) return null;
        try {
            return PaymentMethod.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new AdminValidationException(
                    "Invalid paymentMethod filter.",
                    Map.of("paymentMethod", "Unsupported payment method.")
            );
        }
    }

    private static String normalizeOptional(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
