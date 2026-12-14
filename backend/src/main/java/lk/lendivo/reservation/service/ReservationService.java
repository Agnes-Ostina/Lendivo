package lk.lendivo.reservation.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lk.lendivo.catalogue.domain.RentalItem;
import lk.lendivo.catalogue.domain.RentalItemOwnerType;
import lk.lendivo.catalogue.repository.RentalItemRepository;
import lk.lendivo.identity.domain.RoleCode;
import lk.lendivo.identity.domain.User;
import lk.lendivo.identity.repository.UserRepository;
import lk.lendivo.identity.security.AuthenticatedUserPrincipal;
import lk.lendivo.notification.service.WorkflowNotificationPublisher;
import lk.lendivo.pricing.service.RentalSettlementService;
import lk.lendivo.provider.domain.ProviderProfile;
import lk.lendivo.reservation.domain.Reservation;
import lk.lendivo.reservation.domain.ReservationItem;
import lk.lendivo.reservation.domain.ReservationStatus;
import lk.lendivo.reservation.domain.ReservationStatusHistory;
import lk.lendivo.reservation.exception.InsufficientAvailabilityException;
import lk.lendivo.reservation.exception.InvalidReservationTransitionException;
import lk.lendivo.reservation.exception.ReservationAccessDeniedException;
import lk.lendivo.reservation.exception.ReservationNotFoundException;
import lk.lendivo.reservation.exception.ReservationValidationException;
import lk.lendivo.reservation.repository.ReservationItemRepository;
import lk.lendivo.reservation.repository.ReservationRepository;
import lk.lendivo.reservation.repository.ReservationStatusHistoryRepository;
import lk.lendivo.reservation.web.dto.CancelReservationRequest;
import lk.lendivo.reservation.web.dto.CreateReservationItemRequest;
import lk.lendivo.reservation.web.dto.CreateReservationRequest;
import lk.lendivo.reservation.web.dto.ReservationDetailResponse;
import lk.lendivo.reservation.web.dto.ReservationItemResponse;
import lk.lendivo.reservation.web.dto.ReservationPageResponse;
import lk.lendivo.reservation.web.dto.ReservationStatusHistoryResponse;
import lk.lendivo.reservation.web.dto.ReservationSummaryResponse;
import lk.lendivo.reservation.web.dto.TransitionReservationStatusRequest;
import lk.lendivo.shop.domain.Shop;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReservationService {

    public static final int DEFAULT_PAGE = 0;
    public static final int DEFAULT_PAGE_SIZE = 10;
    public static final int MAX_PAGE_SIZE = 50;

    private static final DateTimeFormatter REF_DATE_FORMAT = DateTimeFormatter.BASIC_ISO_DATE;

    private final ReservationRepository reservationRepository;
    private final ReservationItemRepository reservationItemRepository;
    private final ReservationStatusHistoryRepository historyRepository;
    private final RentalItemRepository rentalItemRepository;
    private final UserRepository userRepository;
    private final RentalSettlementService rentalSettlementService;
    private final WorkflowNotificationPublisher notificationPublisher;

    public ReservationService(
            ReservationRepository reservationRepository,
            ReservationItemRepository reservationItemRepository,
            ReservationStatusHistoryRepository historyRepository,
            RentalItemRepository rentalItemRepository,
            UserRepository userRepository,
            RentalSettlementService rentalSettlementService,
            WorkflowNotificationPublisher notificationPublisher
    ) {
        this.reservationRepository = reservationRepository;
        this.reservationItemRepository = reservationItemRepository;
        this.historyRepository = historyRepository;
        this.rentalItemRepository = rentalItemRepository;
        this.userRepository = userRepository;
        this.rentalSettlementService = rentalSettlementService;
        this.notificationPublisher = notificationPublisher;
    }

    @Transactional
    public ReservationDetailResponse createReservation(
            AuthenticatedUserPrincipal principal,
            CreateReservationRequest request
    ) {
        // Anti-IDOR check: never allow a request to spoof another customer's ID
        if (request.customerId() != null && !request.customerId().equals(principal.userId())) {
            throw new ReservationAccessDeniedException(
                    "You cannot create a reservation on behalf of another customer.");
        }

        User customer = requireActiveUser(principal.userId());
        int rentalDays = ReservationPricingHelper.validateAndCalculateRentalDays(
                request.startDate(),
                request.endDate()
        );

        // Validate unique item IDs in the request and keep requested quantities by item ID
        Map<UUID, Integer> requestedQuantities = new LinkedHashMap<>();
        for (CreateReservationItemRequest line : request.items()) {
            if (requestedQuantities.containsKey(line.rentalItemId())) {
                throw new ReservationValidationException(
                        "Duplicate rental item in reservation request.",
                        Map.of("items", "Each rental item may appear only once per reservation.")
                );
            }
            requestedQuantities.put(line.rentalItemId(), line.quantity());
        }

        // Acquire PostgreSQL row-level pessimistic write locks (SELECT ... FOR UPDATE) in
        // deterministic ascending UUID order to eliminate deadlocks and prevent double bookings.
        List<UUID> sortedItemIds = requestedQuantities.keySet().stream()
                .sorted(Comparator.naturalOrder())
                .toList();

        Map<UUID, RentalItem> lockedItems = new LinkedHashMap<>();
        for (UUID itemId : sortedItemIds) {
            RentalItem locked = rentalItemRepository.findByIdForUpdate(itemId)
                    .orElseThrow(() -> new ReservationValidationException(
                            "One or more requested rental items do not exist.",
                            Map.of("items", "Requested rental item was not found.")
                    ));
            lockedItems.put(itemId, locked);
        }

        // Validate eligibility, consistent single-provider ownership, and live availability under lock
        UUID expectedProviderUserId = null;
        RentalItemOwnerType expectedOwnerType = null;
        Shop reservationShop = null;
        ProviderProfile reservationProviderProfile = null;

        List<PreparedLine> preparedLines = new ArrayList<>();
        BigDecimal totalRentalAmount = BigDecimal.ZERO;
        BigDecimal totalDepositAmount = BigDecimal.ZERO;

        for (Map.Entry<UUID, Integer> entry : requestedQuantities.entrySet()) {
            RentalItem item = lockedItems.get(entry.getKey());
            int qty = entry.getValue();

            if (!ReservationPricingHelper.isReservableListing(item)) {
                throw new ReservationValidationException(
                        "Rental item \"" + item.getName() + "\" is not currently available for reservation.",
                        Map.of("items", "Only active published listings from approved providers can be reserved.")
                );
            }

            UUID ownerUserId = item.resolveOwnerUserId();
            if (ownerUserId.equals(customer.getId())) {
                throw new ReservationValidationException(
                        "You cannot reserve your own rental listing.",
                        Map.of("items", "Providers cannot reserve their own listings.")
                );
            }

            ProviderProfile itemProviderProfile = item.getOwnerType() == RentalItemOwnerType.SHOP
                    ? item.getShop().getProviderProfile()
                    : item.getProviderProfile();

            if (expectedProviderUserId == null) {
                expectedProviderUserId = ownerUserId;
                expectedOwnerType = item.getOwnerType();
                reservationShop = item.getShop();
                reservationProviderProfile = itemProviderProfile;
            } else {
                boolean sameProvider = expectedProviderUserId.equals(ownerUserId)
                        && expectedOwnerType == item.getOwnerType()
                        && (reservationShop == null
                                ? item.getShop() == null
                                : item.getShop() != null && reservationShop.getId().equals(item.getShop().getId()));
                if (!sameProvider) {
                    throw new ReservationValidationException(
                            "All items in a single reservation must belong to the same rental shop or individual lender.",
                            Map.of("items", "Create separate reservations for items from different providers.")
                    );
                }
            }

            // Recalculate reserved quantity AFTER obtaining the FOR UPDATE lock on rental_items
            int reservedQuantity = reservationItemRepository.sumReservedQuantityOverlapping(
                    item.getId(),
                    request.startDate(),
                    request.endDate(),
                    ReservationStatus.INVENTORY_CONSUMING_STATUSES
            );
            int availableQuantity = Math.max(0, item.getTotalQuantity() - reservedQuantity);
            if (availableQuantity < qty) {
                throw new InsufficientAvailabilityException(
                        "Insufficient availability for \"" + item.getName() + "\": requested "
                                + qty + ", but only " + availableQuantity + " available for "
                                + request.startDate() + " to " + request.endDate() + "."
                );
            }

            // Compute authoritative line totals from database rates
            BigDecimal lineRental = ReservationPricingHelper.calculateLineRentalTotal(
                    item.getRentalRate(),
                    item.getRentalRateUnit(),
                    rentalDays,
                    qty
            );
            BigDecimal lineDeposit = ReservationPricingHelper.calculateLineDepositTotal(
                    item.getRefundableDeposit(),
                    qty
            );

            totalRentalAmount = totalRentalAmount.add(lineRental);
            totalDepositAmount = totalDepositAmount.add(lineDeposit);
            preparedLines.add(new PreparedLine(item, qty, lineRental, lineDeposit));
        }

        User providerUser = reservationProviderProfile.getUser();
        String reference = generateReservationReference();
        Reservation reservation = new Reservation(
                reference,
                customer,
                providerUser,
                expectedOwnerType,
                reservationShop,
                reservationProviderProfile,
                request.startDate(),
                request.endDate(),
                rentalDays,
                totalRentalAmount,
                totalDepositAmount,
                normalizeOptional(request.notes())
        );

        Reservation savedReservation = reservationRepository.saveAndFlush(reservation);

        List<ReservationItem> savedItems = new ArrayList<>(preparedLines.size());
        for (PreparedLine line : preparedLines) {
            ReservationItem resItem = new ReservationItem(
                    savedReservation,
                    line.item(),
                    line.item().getName(),
                    line.quantity(),
                    line.item().getRentalRate(),
                    line.item().getRentalRateUnit(),
                    line.item().getRefundableDeposit(),
                    line.lineRental(),
                    line.lineDeposit()
            );
            savedItems.add(reservationItemRepository.saveAndFlush(resItem));
        }

        ReservationStatusHistory initialHistory = historyRepository.saveAndFlush(
                new ReservationStatusHistory(
                        savedReservation,
                        null,
                        ReservationStatus.RESERVED,
                        customer,
                        "Reservation created."
                )
        );

        rentalSettlementService.createChargeBreakdownSnapshot(
                savedReservation,
                preparedLines.get(0).item().getRentalRateUnit()
        );

        notificationPublisher.notifyReservationCreated(savedReservation);

        return ReservationDetailResponse.from(
                savedReservation,
                savedItems.stream().map(ReservationItemResponse::from).toList(),
                List.of(ReservationStatusHistoryResponse.from(initialHistory))
        );
    }

    @Transactional(readOnly = true)
    public ReservationPageResponse<ReservationSummaryResponse> listCustomerReservations(
            AuthenticatedUserPrincipal principal,
            String rawStatus,
            Integer rawPage,
            Integer rawSize
    ) {
        requireActiveUser(principal.userId());
        ReservationStatus statusFilter = parseOptionalStatus(rawStatus);
        Pageable pageable = buildPageable(rawPage, rawSize);

        Page<Reservation> page = statusFilter == null
                ? reservationRepository.findByCustomerIdOrderByCreatedAtDesc(principal.userId(), pageable)
                : reservationRepository.findByCustomerIdAndStatusOrderByCreatedAtDesc(
                        principal.userId(), statusFilter, pageable);

        return toPageResponse(page);
    }

    @Transactional(readOnly = true)
    public ReservationPageResponse<ReservationSummaryResponse> listProviderReservations(
            AuthenticatedUserPrincipal principal,
            String rawStatus,
            Integer rawPage,
            Integer rawSize
    ) {
        requireActiveUser(principal.userId());
        ReservationStatus statusFilter = parseOptionalStatus(rawStatus);
        Pageable pageable = buildPageable(rawPage, rawSize);

        Page<Reservation> page;
        if (isAdmin(principal)) {
            page = statusFilter == null
                    ? reservationRepository.findAllByOrderByCreatedAtDesc(pageable)
                    : reservationRepository.findByStatusOrderByCreatedAtDesc(statusFilter, pageable);
        } else {
            page = statusFilter == null
                    ? reservationRepository.findByProviderUserIdOrderByCreatedAtDesc(principal.userId(), pageable)
                    : reservationRepository.findByProviderUserIdAndStatusOrderByCreatedAtDesc(
                            principal.userId(), statusFilter, pageable);
        }

        return toPageResponse(page);
    }

    @Transactional(readOnly = true)
    public ReservationDetailResponse getReservationDetail(
            AuthenticatedUserPrincipal principal,
            UUID reservationId
    ) {
        requireActiveUser(principal.userId());
        Reservation reservation = reservationRepository.findWithDetailsById(reservationId)
                .orElseThrow(ReservationNotFoundException::new);

        assertCanView(principal, reservation);
        return buildDetailResponse(reservation);
    }

    @Transactional
    public ReservationDetailResponse cancelReservation(
            AuthenticatedUserPrincipal principal,
            UUID reservationId,
            CancelReservationRequest request
    ) {
        User actor = requireActiveUser(principal.userId());
        Reservation reservation = reservationRepository.findWithDetailsById(reservationId)
                .orElseThrow(ReservationNotFoundException::new);

        assertCanCancel(principal, reservation);

        ReservationStatus previous = reservation.getStatus();
        if (!previous.isCancellable()) {
            throw new InvalidReservationTransitionException(
                    "Reservation in status " + previous + " cannot be cancelled.");
        }

        String reason = request == null ? null : normalizeOptional(request.reason());
        reservation.cancel(reason);
        Reservation saved = reservationRepository.saveAndFlush(reservation);

        String historyNote = reason != null ? "Cancelled: " + reason : "Reservation cancelled.";
        historyRepository.saveAndFlush(new ReservationStatusHistory(
                saved,
                previous,
                ReservationStatus.CANCELLED,
                actor,
                historyNote
        ));

        notificationPublisher.notifyReservationCancelled(saved, actor.getId(), reason);

        return buildDetailResponse(saved);
    }

    @Transactional
    public ReservationDetailResponse transitionStatus(
            AuthenticatedUserPrincipal principal,
            UUID reservationId,
            TransitionReservationStatusRequest request
    ) {
        User actor = requireActiveUser(principal.userId());
        Reservation reservation = reservationRepository.findWithDetailsById(reservationId)
                .orElseThrow(ReservationNotFoundException::new);

        assertCanTransitionOperationalStatus(principal, reservation);

        ReservationStatus previous = reservation.getStatus();
        ReservationStatus target = request.targetStatus();

        if (target == ReservationStatus.CANCELLED) {
            throw new InvalidReservationTransitionException(
                    "Use the dedicated cancellation endpoint to cancel a reservation.");
        }

        if (!previous.canTransitionOperationallyTo(target)) {
            ReservationStatus expectedNext = previous.nextOperationalStatus();
            String guidance = expectedNext != null
                    ? " Next valid operational status is " + expectedNext + "."
                    : " This reservation is in a terminal status.";
            throw new InvalidReservationTransitionException(
                    "Cannot transition reservation from " + previous + " to " + target + "." + guidance);
        }

        reservation.transitionTo(target);
        Reservation saved = reservationRepository.saveAndFlush(reservation);

        String note = normalizeOptional(request.note());
        historyRepository.saveAndFlush(new ReservationStatusHistory(
                saved,
                previous,
                target,
                actor,
                note != null ? note : "Status updated to " + target + "."
        ));

        return buildDetailResponse(saved);
    }

    private ReservationPageResponse<ReservationSummaryResponse> toPageResponse(Page<Reservation> page) {
        List<Reservation> content = page.getContent();
        if (content.isEmpty()) {
            return new ReservationPageResponse<>(
                    List.of(),
                    page.getNumber(),
                    page.getSize(),
                    page.getTotalElements(),
                    page.getTotalPages(),
                    page.hasNext(),
                    page.hasPrevious()
            );
        }

        List<UUID> reservationIds = content.stream().map(Reservation::getId).toList();
        Map<UUID, List<ReservationItemResponse>> itemsByReservation = reservationItemRepository
                .findAllByReservationIdInOrderByReservationIdAscCreatedAtAsc(reservationIds)
                .stream()
                .collect(Collectors.groupingBy(
                        item -> item.getReservation().getId(),
                        Collectors.mapping(ReservationItemResponse::from, Collectors.toList())
                ));

        List<ReservationSummaryResponse> summaries = content.stream()
                .map(res -> ReservationSummaryResponse.from(
                        res,
                        itemsByReservation.getOrDefault(res.getId(), List.of())))
                .toList();

        return new ReservationPageResponse<>(
                summaries,
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.hasNext(),
                page.hasPrevious()
        );
    }

    private ReservationDetailResponse buildDetailResponse(Reservation reservation) {
        List<ReservationItemResponse> items = reservationItemRepository
                .findAllByReservationIdOrderByCreatedAtAsc(reservation.getId())
                .stream()
                .map(ReservationItemResponse::from)
                .toList();

        List<ReservationStatusHistoryResponse> history = historyRepository
                .findAllByReservationIdOrderByChangedAtAsc(reservation.getId())
                .stream()
                .map(ReservationStatusHistoryResponse::from)
                .toList();

        return ReservationDetailResponse.from(reservation, items, history);
    }

    private void assertCanView(AuthenticatedUserPrincipal principal, Reservation reservation) {
        if (isAdmin(principal)) {
            return;
        }
        boolean isCustomer = reservation.getCustomer().getId().equals(principal.userId());
        boolean isProvider = reservation.getProviderUser().getId().equals(principal.userId());
        if (!isCustomer && !isProvider) {
            throw new ReservationAccessDeniedException(
                    "You do not have permission to view this reservation.");
        }
    }

    private void assertCanCancel(AuthenticatedUserPrincipal principal, Reservation reservation) {
        if (isAdmin(principal)) {
            return;
        }
        boolean isCustomer = reservation.getCustomer().getId().equals(principal.userId());
        boolean isProvider = reservation.getProviderUser().getId().equals(principal.userId());
        if (!isCustomer && !isProvider) {
            throw new ReservationAccessDeniedException(
                    "You do not have permission to cancel this reservation.");
        }
    }

    private void assertCanTransitionOperationalStatus(
            AuthenticatedUserPrincipal principal,
            Reservation reservation
    ) {
        if (isAdmin(principal)) {
            return;
        }
        if (!reservation.getProviderUser().getId().equals(principal.userId())) {
            throw new ReservationAccessDeniedException(
                    "Only the owning provider can update operational reservation statuses.");
        }
    }

    private User requireActiveUser(UUID userId) {
        User user = userRepository.findWithRolesById(userId)
                .orElseThrow(() -> new ReservationAccessDeniedException("Account is not active."));
        if (!user.isActive()) {
            throw new ReservationAccessDeniedException("Inactive accounts cannot perform reservation actions.");
        }
        return user;
    }

    private static boolean isAdmin(AuthenticatedUserPrincipal principal) {
        return principal.roles().contains(RoleCode.ADMIN);
    }

    private static ReservationStatus parseOptionalStatus(String rawStatus) {
        String normalized = normalizeOptional(rawStatus);
        if (normalized == null || normalized.equalsIgnoreCase("ALL")) {
            return null;
        }
        try {
            return ReservationStatus.valueOf(normalized.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new ReservationValidationException(
                    "Invalid reservation status filter.",
                    Map.of("status", "Unsupported reservation status value.")
            );
        }
    }

    private static Pageable buildPageable(Integer rawPage, Integer rawSize) {
        Map<String, String> errors = new LinkedHashMap<>();
        int page = rawPage == null ? DEFAULT_PAGE : rawPage;
        int size = rawSize == null ? DEFAULT_PAGE_SIZE : rawSize;
        if (page < 0) {
            errors.put("page", "Page number must be 0 or greater.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            errors.put("size", "Page size must be between 1 and " + MAX_PAGE_SIZE + ".");
        }
        if (!errors.isEmpty()) {
            throw new ReservationValidationException("Invalid pagination parameters.", errors);
        }
        return PageRequest.of(page, size);
    }

    private static String generateReservationReference() {
        String datePart = LocalDate.now().format(REF_DATE_FORMAT);
        String randomPart = UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase(Locale.ROOT);
        return "LND-" + datePart + "-" + randomPart;
    }

    private static String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private record PreparedLine(
            RentalItem item,
            int quantity,
            BigDecimal lineRental,
            BigDecimal lineDeposit
    ) {
    }
}
