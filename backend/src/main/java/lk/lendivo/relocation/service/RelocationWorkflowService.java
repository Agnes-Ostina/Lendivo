package lk.lendivo.relocation.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lk.lendivo.catalogue.domain.ItemCategory;
import lk.lendivo.catalogue.domain.RentalItem;
import lk.lendivo.catalogue.domain.RentalItemOwnerType;
import lk.lendivo.catalogue.exception.ItemCategoryNotFoundException;
import lk.lendivo.catalogue.repository.ItemCategoryRepository;
import lk.lendivo.catalogue.repository.RentalItemRepository;
import lk.lendivo.catalogue.service.RentalItemService;
import lk.lendivo.catalogue.web.dto.CreateRentalItemRequest;
import lk.lendivo.catalogue.web.dto.ItemConditionRequest;
import lk.lendivo.catalogue.web.dto.RentalItemResponse;
import lk.lendivo.identity.domain.RoleCode;
import lk.lendivo.identity.domain.User;
import lk.lendivo.identity.repository.UserRepository;
import lk.lendivo.identity.security.AuthenticatedUserPrincipal;
import lk.lendivo.provider.domain.ProviderProfile;
import lk.lendivo.provider.domain.ProviderType;
import lk.lendivo.provider.domain.VerificationStatus;
import lk.lendivo.provider.repository.ProviderProfileRepository;
import lk.lendivo.relocation.domain.PreferredContactMethod;
import lk.lendivo.relocation.domain.RelocationDecisionType;
import lk.lendivo.relocation.domain.RelocationOffer;
import lk.lendivo.relocation.domain.RelocationOfferStatus;
import lk.lendivo.relocation.domain.RelocationReviewDecision;
import lk.lendivo.relocation.domain.RelocationStatusHistory;
import lk.lendivo.relocation.domain.RelocationSubmission;
import lk.lendivo.relocation.domain.RelocationSubmissionImage;
import lk.lendivo.relocation.domain.RelocationSubmissionStatus;
import lk.lendivo.relocation.exception.RelocationAccessDeniedException;
import lk.lendivo.relocation.exception.RelocationConflictException;
import lk.lendivo.relocation.exception.RelocationOfferNotFoundException;
import lk.lendivo.relocation.exception.RelocationSubmissionNotFoundException;
import lk.lendivo.relocation.exception.RelocationValidationException;
import lk.lendivo.relocation.repository.RelocationOfferRepository;
import lk.lendivo.relocation.repository.RelocationReviewDecisionRepository;
import lk.lendivo.relocation.repository.RelocationStatusHistoryRepository;
import lk.lendivo.relocation.repository.RelocationSubmissionImageRepository;
import lk.lendivo.relocation.repository.RelocationSubmissionRepository;
import lk.lendivo.relocation.web.dto.ConvertToInventoryRequest;
import lk.lendivo.relocation.web.dto.CreateRelocationOfferRequest;
import lk.lendivo.relocation.web.dto.CreateRelocationSubmissionRequest;
import lk.lendivo.relocation.web.dto.InventoryConversionResponse;
import lk.lendivo.relocation.web.dto.ParticipatingShopResponse;
import lk.lendivo.relocation.web.dto.ProvideMoreInfoRequest;
import lk.lendivo.relocation.web.dto.RelocationOfferResponse;
import lk.lendivo.relocation.web.dto.RelocationReviewDecisionResponse;
import lk.lendivo.relocation.web.dto.RelocationStatusHistoryResponse;
import lk.lendivo.relocation.web.dto.RelocationSubmissionDetailResponse;
import lk.lendivo.relocation.web.dto.RelocationSubmissionImageResponse;
import lk.lendivo.relocation.web.dto.RelocationSubmissionSummaryResponse;
import lk.lendivo.relocation.web.dto.RequestMoreInfoRequest;
import lk.lendivo.relocation.web.dto.RespondToOfferRequest;
import lk.lendivo.relocation.web.dto.ShopDecisionRequest;
import lk.lendivo.relocation.web.dto.UpdateRelocationSubmissionRequest;
import lk.lendivo.shop.domain.Shop;
import lk.lendivo.shop.repository.ShopRepository;
import lk.lendivo.storage.ObjectStorageService;
import lk.lendivo.notification.service.WorkflowNotificationPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RelocationWorkflowService {

    private static final DateTimeFormatter REF_DATE_FORMAT = DateTimeFormatter.BASIC_ISO_DATE;
    private static final String DEFAULT_CURRENCY = "LKR";

    private final RelocationSubmissionRepository submissionRepository;
    private final RelocationSubmissionImageRepository imageRepository;
    private final RelocationOfferRepository offerRepository;
    private final RelocationReviewDecisionRepository decisionRepository;
    private final RelocationStatusHistoryRepository historyRepository;
    private final RelocationStateMachine stateMachine;
    private final ShopRepository shopRepository;
    private final ItemCategoryRepository categoryRepository;
    private final ProviderProfileRepository providerProfileRepository;
    private final UserRepository userRepository;
    private final RentalItemService rentalItemService;
    private final RentalItemRepository rentalItemRepository;
    private final ObjectStorageService objectStorageService;
    private final WorkflowNotificationPublisher notificationPublisher;

    public RelocationWorkflowService(
            RelocationSubmissionRepository submissionRepository,
            RelocationSubmissionImageRepository imageRepository,
            RelocationOfferRepository offerRepository,
            RelocationReviewDecisionRepository decisionRepository,
            RelocationStatusHistoryRepository historyRepository,
            RelocationStateMachine stateMachine,
            ShopRepository shopRepository,
            ItemCategoryRepository categoryRepository,
            ProviderProfileRepository providerProfileRepository,
            UserRepository userRepository,
            RentalItemService rentalItemService,
            RentalItemRepository rentalItemRepository,
            ObjectStorageService objectStorageService,
            WorkflowNotificationPublisher notificationPublisher
    ) {
        this.submissionRepository = submissionRepository;
        this.imageRepository = imageRepository;
        this.offerRepository = offerRepository;
        this.decisionRepository = decisionRepository;
        this.historyRepository = historyRepository;
        this.stateMachine = stateMachine;
        this.shopRepository = shopRepository;
        this.categoryRepository = categoryRepository;
        this.providerProfileRepository = providerProfileRepository;
        this.userRepository = userRepository;
        this.rentalItemService = rentalItemService;
        this.rentalItemRepository = rentalItemRepository;
        this.objectStorageService = objectStorageService;
        this.notificationPublisher = notificationPublisher;
    }

    @Transactional(readOnly = true)
    public List<ParticipatingShopResponse> listParticipatingShops(AuthenticatedUserPrincipal principal) {
        requireActiveUser(principal.userId());
        return shopRepository.findAllParticipatingRelocationShops()
                .stream()
                .map(ParticipatingShopResponse::from)
                .toList();
    }

    // ==================== SELLER OPERATIONS ====================

    @Transactional
    public RelocationSubmissionDetailResponse createSubmission(
            AuthenticatedUserPrincipal principal,
            CreateRelocationSubmissionRequest request
    ) {
        if (request.sellerUserId() != null && !request.sellerUserId().equals(principal.userId())) {
            throw new RelocationAccessDeniedException(
                    "You cannot create a relocation submission on behalf of another seller.");
        }

        User seller = requireActiveUser(principal.userId());
        Shop shop = shopRepository.findWithOwnerById(request.assignedShopId())
                .orElseThrow(() -> new RelocationValidationException(
                        "Selected participating shop does not exist.",
                        Map.of("assignedShopId", "Select an eligible active participating shop.")
                ));

        if (!shop.isActive()
                || shop.getProviderProfile().getVerificationStatus() != VerificationStatus.APPROVED) {
            throw new RelocationValidationException(
                    "Selected shop is not currently eligible to accept relocation submissions.",
                    Map.of("assignedShopId", "Only active shops owned by approved providers can accept relocation submissions.")
            );
        }

        if (shop.getProviderProfile().getUser().getId().equals(seller.getId())) {
            throw new RelocationValidationException(
                    "You cannot submit a relocation item to your own shop.",
                    Map.of("assignedShopId", "Choose a participating shop owned by another provider.")
            );
        }

        ItemCategory category = categoryRepository.findByIdAndActiveTrue(request.categoryId())
                .orElseThrow(ItemCategoryNotFoundException::new);

        ProviderProfile sellerProfile = providerProfileRepository
                .findByUserIdAndProviderType(seller.getId(), ProviderType.RELOCATION_SELLER)
                .orElse(null);

        BigDecimal expectedPrice = request.expectedSellingPrice() == null
                ? null
                : request.expectedSellingPrice().setScale(2, RoundingMode.HALF_UP);

        PreferredContactMethod contactMethod = request.preferredContactMethod() != null
                ? request.preferredContactMethod()
                : PreferredContactMethod.PHONE;

        RelocationSubmission submission = new RelocationSubmission(
                generateSubmissionReference(),
                seller,
                sellerProfile,
                shop,
                category,
                request.itemTitle().trim(),
                request.itemDescription().trim(),
                normalizeOptional(request.brandOrModel()),
                request.itemCondition(),
                normalizeOptional(request.existingDefects()),
                normalizeOptional(request.conditionNotes()),
                expectedPrice,
                DEFAULT_CURRENCY,
                request.contactName().trim(),
                request.contactPhone().trim(),
                contactMethod,
                request.collectionAddress().trim(),
                request.collectionCity().trim(),
                normalizeOptional(request.collectionInstructions()),
                normalizeOptional(request.additionalNotes())
        );

        RelocationSubmission saved = submissionRepository.saveAndFlush(submission);
        historyRepository.saveAndFlush(new RelocationStatusHistory(
                saved,
                null,
                RelocationSubmissionStatus.SUBMITTED,
                seller,
                "Submission created and assigned to " + shop.getName() + "."
        ));

        return toDetailResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<RelocationSubmissionSummaryResponse> listSellerSubmissions(
            AuthenticatedUserPrincipal principal,
            String rawStatus
    ) {
        requireActiveUser(principal.userId());
        RelocationSubmissionStatus statusFilter = parseOptionalStatus(rawStatus);

        List<RelocationSubmission> subs = submissionRepository
                .findAllBySellerUserIdOrderByCreatedAtDesc(principal.userId())
                .stream()
                .filter(s -> statusFilter == null || s.getStatus() == statusFilter)
                .toList();
        return toSummaryList(subs);
    }

    @Transactional(readOnly = true)
    public RelocationSubmissionDetailResponse getSubmissionDetail(
            AuthenticatedUserPrincipal principal,
            UUID submissionId
    ) {
        requireActiveUser(principal.userId());
        RelocationSubmission sub = submissionRepository.findWithDetailsById(submissionId)
                .orElseThrow(RelocationSubmissionNotFoundException::new);
        assertCanView(principal, sub);
        return toDetailResponse(sub);
    }

    @Transactional
    public RelocationSubmissionDetailResponse updateSubmission(
            AuthenticatedUserPrincipal principal,
            UUID submissionId,
            UpdateRelocationSubmissionRequest request
    ) {
        User seller = requireActiveUser(principal.userId());
        RelocationSubmission sub = lockAndLoadSubmission(submissionId);
        assertOwningSeller(principal, sub);

        if (!sub.getStatus().isSellerEditable()) {
            throw new RelocationConflictException(
                    "Submission cannot be edited while in status " + sub.getStatus() + ".");
        }

        ItemCategory category = categoryRepository.findByIdAndActiveTrue(request.categoryId())
                .orElseThrow(ItemCategoryNotFoundException::new);

        BigDecimal expectedPrice = request.expectedSellingPrice() == null
                ? null
                : request.expectedSellingPrice().setScale(2, RoundingMode.HALF_UP);

        sub.updateSellerDetails(
                category,
                request.itemTitle().trim(),
                request.itemDescription().trim(),
                normalizeOptional(request.brandOrModel()),
                request.itemCondition(),
                normalizeOptional(request.existingDefects()),
                normalizeOptional(request.conditionNotes()),
                expectedPrice,
                request.contactName().trim(),
                request.contactPhone().trim(),
                request.preferredContactMethod() != null ? request.preferredContactMethod() : sub.getPreferredContactMethod(),
                request.collectionAddress().trim(),
                request.collectionCity().trim(),
                normalizeOptional(request.collectionInstructions()),
                normalizeOptional(request.additionalNotes())
        );

        RelocationSubmission saved = submissionRepository.saveAndFlush(sub);
        return toDetailResponse(saved);
    }

    @Transactional
    public RelocationSubmissionDetailResponse provideMoreInformation(
            AuthenticatedUserPrincipal principal,
            UUID submissionId,
            ProvideMoreInfoRequest request
    ) {
        User seller = requireActiveUser(principal.userId());
        RelocationSubmission sub = lockAndLoadSubmission(submissionId);
        assertOwningSeller(principal, sub);

        RelocationSubmissionStatus prev = sub.getStatus();
        stateMachine.assertCanTransition(prev, RelocationSubmissionStatus.INFORMATION_PROVIDED);

        String responseMsg = request.responseMessage().trim();
        sub.recordSellerResponse(responseMsg);
        sub.transitionTo(RelocationSubmissionStatus.INFORMATION_PROVIDED);
        RelocationSubmission saved = submissionRepository.saveAndFlush(sub);

        historyRepository.saveAndFlush(new RelocationStatusHistory(
                saved,
                prev,
                RelocationSubmissionStatus.INFORMATION_PROVIDED,
                seller,
                "Seller provided additional information: " + responseMsg
        ));
        notificationPublisher.notifyRelocationInfoProvided(saved);
        return toDetailResponse(saved);
    }

    @Transactional
    public RelocationSubmissionDetailResponse acceptOffer(
            AuthenticatedUserPrincipal principal,
            UUID submissionId,
            UUID offerId,
            RespondToOfferRequest request
    ) {
        User seller = requireActiveUser(principal.userId());
        RelocationSubmission sub = lockAndLoadSubmission(submissionId);
        assertOwningSeller(principal, sub);

        RelocationOffer offer = offerRepository.findByIdAndSubmissionIdForUpdate(offerId, submissionId)
                .orElseThrow(RelocationOfferNotFoundException::new);

        if (offer.getStatus() != RelocationOfferStatus.PENDING) {
            throw new RelocationConflictException(
                    "Offer cannot be accepted because its status is " + offer.getStatus() + ".");
        }

        if (offer.isExpiredAt(Instant.now())) {
            offer.markExpired();
            offerRepository.saveAndFlush(offer);
            throw new RelocationConflictException(
                    "This offer has expired and can no longer be accepted.");
        }

        RelocationSubmissionStatus prev = sub.getStatus();
        stateMachine.assertCanTransition(prev, RelocationSubmissionStatus.OFFER_ACCEPTED);

        String note = request == null ? null : normalizeOptional(request.responseNote());
        offer.accept(seller, note);
        offerRepository.saveAndFlush(offer);

        sub.transitionTo(RelocationSubmissionStatus.OFFER_ACCEPTED);
        RelocationSubmission saved = submissionRepository.saveAndFlush(sub);

        historyRepository.saveAndFlush(new RelocationStatusHistory(
                saved,
                prev,
                RelocationSubmissionStatus.OFFER_ACCEPTED,
                seller,
                note != null
                        ? "Seller accepted offer of " + offer.getOfferAmount() + " " + offer.getCurrency() + ": " + note
                        : "Seller accepted offer of " + offer.getOfferAmount() + " " + offer.getCurrency() + "."
        ));
        notificationPublisher.notifyRelocationOfferAccepted(saved, offer);
        return toDetailResponse(saved);
    }

    @Transactional
    public RelocationSubmissionDetailResponse declineOffer(
            AuthenticatedUserPrincipal principal,
            UUID submissionId,
            UUID offerId,
            RespondToOfferRequest request
    ) {
        User seller = requireActiveUser(principal.userId());
        RelocationSubmission sub = lockAndLoadSubmission(submissionId);
        assertOwningSeller(principal, sub);

        RelocationOffer offer = offerRepository.findByIdAndSubmissionIdForUpdate(offerId, submissionId)
                .orElseThrow(RelocationOfferNotFoundException::new);

        if (offer.getStatus() != RelocationOfferStatus.PENDING) {
            throw new RelocationConflictException(
                    "Offer cannot be declined because its status is " + offer.getStatus() + ".");
        }

        RelocationSubmissionStatus prev = sub.getStatus();
        stateMachine.assertCanTransition(prev, RelocationSubmissionStatus.OFFER_DECLINED);

        String note = request == null ? null : normalizeOptional(request.responseNote());
        offer.decline(seller, note);
        offerRepository.saveAndFlush(offer);

        sub.transitionTo(RelocationSubmissionStatus.OFFER_DECLINED);
        RelocationSubmission saved = submissionRepository.saveAndFlush(sub);

        historyRepository.saveAndFlush(new RelocationStatusHistory(
                saved,
                prev,
                RelocationSubmissionStatus.OFFER_DECLINED,
                seller,
                note != null
                        ? "Seller declined offer: " + note
                        : "Seller declined offer of " + offer.getOfferAmount() + " " + offer.getCurrency() + "."
        ));
        notificationPublisher.notifyRelocationOfferDeclined(saved, offer);
        return toDetailResponse(saved);
    }

    @Transactional
    public RelocationSubmissionDetailResponse withdrawSubmission(
            AuthenticatedUserPrincipal principal,
            UUID submissionId,
            ShopDecisionRequest request
    ) {
        User seller = requireActiveUser(principal.userId());
        RelocationSubmission sub = lockAndLoadSubmission(submissionId);
        assertOwningSeller(principal, sub);

        RelocationSubmissionStatus prev = sub.getStatus();
        stateMachine.assertCanTransition(prev, RelocationSubmissionStatus.WITHDRAWN);

        withdrawPendingOffers(sub.getId(), seller, "Submission withdrawn by seller.");

        sub.transitionTo(RelocationSubmissionStatus.WITHDRAWN);
        RelocationSubmission saved = submissionRepository.saveAndFlush(sub);

        String reason = request == null ? null : normalizeOptional(request.reason());
        historyRepository.saveAndFlush(new RelocationStatusHistory(
                saved,
                prev,
                RelocationSubmissionStatus.WITHDRAWN,
                seller,
                reason != null ? "Submission withdrawn: " + reason : "Submission withdrawn by seller."
        ));
        return toDetailResponse(saved);
    }

    // ==================== SHOP OPERATIONS ====================

    @Transactional(readOnly = true)
    public List<RelocationSubmissionSummaryResponse> listShopSubmissions(
            AuthenticatedUserPrincipal principal,
            UUID requestedShopId,
            String rawStatus
    ) {
        requireActiveUser(principal.userId());
        RelocationSubmissionStatus statusFilter = parseOptionalStatus(rawStatus);

        List<RelocationSubmission> subs;
        if (isAdmin(principal)) {
            subs = requestedShopId != null
                    ? submissionRepository.findAllByAssignedShopIdInOrderByCreatedAtDesc(List.of(requestedShopId))
                    : submissionRepository.findAllByOrderByCreatedAtDesc();
        } else {
            List<Shop> ownedShops = shopRepository.findAllByOwnerUserId(principal.userId());
            List<UUID> ownedShopIds = ownedShops.stream().map(Shop::getId).toList();
            if (requestedShopId != null) {
                if (!ownedShopIds.contains(requestedShopId)) {
                    throw new RelocationAccessDeniedException(
                            "You can only view relocation submissions assigned to your own shops.");
                }
                subs = submissionRepository.findAllByAssignedShopIdInOrderByCreatedAtDesc(List.of(requestedShopId));
            } else if (ownedShopIds.isEmpty()) {
                subs = List.of();
            } else {
                subs = submissionRepository.findAllByAssignedShopIdInOrderByCreatedAtDesc(ownedShopIds);
            }
        }

        List<RelocationSubmission> filtered = subs.stream()
                .filter(s -> statusFilter == null || s.getStatus() == statusFilter)
                .toList();
        return toSummaryList(filtered);
    }

    @Transactional
    public RelocationSubmissionDetailResponse startReview(
            AuthenticatedUserPrincipal principal,
            UUID submissionId,
            ShopDecisionRequest request
    ) {
        User actor = requireActiveUser(principal.userId());
        RelocationSubmission sub = lockAndLoadSubmission(submissionId);
        assertAssignedShopOwnerOrAdmin(principal, sub);

        RelocationSubmissionStatus prev = sub.getStatus();
        stateMachine.assertCanTransition(prev, RelocationSubmissionStatus.UNDER_REVIEW);

        sub.transitionTo(RelocationSubmissionStatus.UNDER_REVIEW);
        RelocationSubmission saved = submissionRepository.saveAndFlush(sub);

        String note = request == null ? null : normalizeOptional(request.reason());
        decisionRepository.saveAndFlush(new RelocationReviewDecision(
                saved,
                saved.getAssignedShop(),
                RelocationDecisionType.START_REVIEW,
                actor,
                note != null ? note : "Started shop review.",
                null
        ));
        historyRepository.saveAndFlush(new RelocationStatusHistory(
                saved,
                prev,
                RelocationSubmissionStatus.UNDER_REVIEW,
                actor,
                note != null ? "Review started: " + note : "Shop started reviewing submission."
        ));
        return toDetailResponse(saved);
    }

    @Transactional
    public RelocationSubmissionDetailResponse requestMoreInformation(
            AuthenticatedUserPrincipal principal,
            UUID submissionId,
            RequestMoreInfoRequest request
    ) {
        User actor = requireActiveUser(principal.userId());
        RelocationSubmission sub = lockAndLoadSubmission(submissionId);
        assertAssignedShopOwnerOrAdmin(principal, sub);

        RelocationSubmissionStatus prev = sub.getStatus();
        stateMachine.assertCanTransition(prev, RelocationSubmissionStatus.MORE_INFORMATION_REQUIRED);

        String message = request.message().trim();
        sub.recordInfoRequest(message);
        sub.transitionTo(RelocationSubmissionStatus.MORE_INFORMATION_REQUIRED);
        RelocationSubmission saved = submissionRepository.saveAndFlush(sub);

        decisionRepository.saveAndFlush(new RelocationReviewDecision(
                saved,
                saved.getAssignedShop(),
                RelocationDecisionType.REQUEST_MORE_INFO,
                actor,
                message,
                null
        ));
        historyRepository.saveAndFlush(new RelocationStatusHistory(
                saved,
                prev,
                RelocationSubmissionStatus.MORE_INFORMATION_REQUIRED,
                actor,
                "Shop requested additional information: " + message
        ));
        notificationPublisher.notifyRelocationInfoRequested(saved, message);
        return toDetailResponse(saved);
    }

    @Transactional
    public RelocationSubmissionDetailResponse createOffer(
            AuthenticatedUserPrincipal principal,
            UUID submissionId,
            CreateRelocationOfferRequest request
    ) {
        User actor = requireActiveUser(principal.userId());
        RelocationSubmission sub = lockAndLoadSubmission(submissionId);
        assertAssignedShopOwnerOrAdmin(principal, sub);

        RelocationSubmissionStatus prev = sub.getStatus();
        stateMachine.assertCanTransition(prev, RelocationSubmissionStatus.OFFER_MADE);

        if (request.expiresAt() != null && !request.expiresAt().isAfter(Instant.now())) {
            throw new RelocationValidationException(
                    "Offer expiry timestamp must be in the future.",
                    Map.of("expiresAt", "Offer expiry must be later than the current time.")
            );
        }

        // Prevent duplicate concurrent PENDING offers
        List<RelocationOffer> existingPending = offerRepository
                .findAllBySubmissionIdAndStatus(sub.getId(), RelocationOfferStatus.PENDING);
        if (!existingPending.isEmpty()) {
            throw new RelocationConflictException(
                    "An active pending offer already exists for this submission.");
        }

        BigDecimal amount = request.offerAmount().setScale(2, RoundingMode.HALF_UP);
        String notes = normalizeOptional(request.offerNotes());

        RelocationOffer savedOffer = offerRepository.saveAndFlush(new RelocationOffer(
                sub,
                sub.getAssignedShop(),
                actor,
                amount,
                DEFAULT_CURRENCY,
                notes,
                request.expiresAt()
        ));

        sub.transitionTo(RelocationSubmissionStatus.OFFER_MADE);
        RelocationSubmission saved = submissionRepository.saveAndFlush(sub);

        decisionRepository.saveAndFlush(new RelocationReviewDecision(
                saved,
                saved.getAssignedShop(),
                RelocationDecisionType.MAKE_OFFER,
                actor,
                notes != null ? notes : "Offer submitted to relocation seller.",
                amount
        ));
        historyRepository.saveAndFlush(new RelocationStatusHistory(
                saved,
                prev,
                RelocationSubmissionStatus.OFFER_MADE,
                actor,
                "Shop made an offer of " + amount + " " + DEFAULT_CURRENCY + "."
        ));
        notificationPublisher.notifyRelocationOfferMade(saved, savedOffer);
        return toDetailResponse(saved);
    }

    @Transactional
    public RelocationSubmissionDetailResponse shopAcceptSubmission(
            AuthenticatedUserPrincipal principal,
            UUID submissionId,
            ShopDecisionRequest request
    ) {
        User actor = requireActiveUser(principal.userId());
        RelocationSubmission sub = lockAndLoadSubmission(submissionId);
        assertAssignedShopOwnerOrAdmin(principal, sub);

        RelocationSubmissionStatus prev = sub.getStatus();
        stateMachine.assertCanTransition(prev, RelocationSubmissionStatus.SHOP_ACCEPTED);

        sub.transitionTo(RelocationSubmissionStatus.SHOP_ACCEPTED);
        RelocationSubmission saved = submissionRepository.saveAndFlush(sub);

        String reason = request == null ? null : normalizeOptional(request.reason());
        decisionRepository.saveAndFlush(new RelocationReviewDecision(
                saved,
                saved.getAssignedShop(),
                RelocationDecisionType.SHOP_ACCEPT,
                actor,
                reason != null ? reason : "Shop explicitly confirmed item acquisition.",
                null
        ));
        historyRepository.saveAndFlush(new RelocationStatusHistory(
                saved,
                prev,
                RelocationSubmissionStatus.SHOP_ACCEPTED,
                actor,
                reason != null ? "Shop confirmed acquisition: " + reason : "Shop explicitly confirmed item acquisition."
        ));
        notificationPublisher.notifyRelocationShopAccepted(saved);
        return toDetailResponse(saved);
    }

    @Transactional
    public RelocationSubmissionDetailResponse rejectSubmission(
            AuthenticatedUserPrincipal principal,
            UUID submissionId,
            ShopDecisionRequest request
    ) {
        User actor = requireActiveUser(principal.userId());
        RelocationSubmission sub = lockAndLoadSubmission(submissionId);
        assertAssignedShopOwnerOrAdmin(principal, sub);

        String reason = request == null ? null : normalizeOptional(request.reason());
        if (reason == null) {
            throw new RelocationValidationException(
                    "A rejection reason is required.",
                    Map.of("reason", "Provide a clear explanation for rejecting this submission.")
            );
        }

        RelocationSubmissionStatus prev = sub.getStatus();
        stateMachine.assertCanTransition(prev, RelocationSubmissionStatus.REJECTED);

        withdrawPendingOffers(sub.getId(), actor, "Submission rejected by shop.");

        sub.transitionTo(RelocationSubmissionStatus.REJECTED);
        RelocationSubmission saved = submissionRepository.saveAndFlush(sub);

        decisionRepository.saveAndFlush(new RelocationReviewDecision(
                saved,
                saved.getAssignedShop(),
                RelocationDecisionType.REJECT,
                actor,
                reason,
                null
        ));
        historyRepository.saveAndFlush(new RelocationStatusHistory(
                saved,
                prev,
                RelocationSubmissionStatus.REJECTED,
                actor,
                "Shop rejected submission: " + reason
        ));
        notificationPublisher.notifyRelocationRejected(saved, reason);
        return toDetailResponse(saved);
    }

    /**
     * Explicit, authorized conversion of a SHOP_ACCEPTED relocation submission into a DRAFT
     * shop rental catalogue item using RentalItemService.createItem(...).
     * Never automatically publishes the created item to the public marketplace.
     */
    @Transactional
    public InventoryConversionResponse convertToInventory(
            AuthenticatedUserPrincipal principal,
            UUID submissionId,
            ConvertToInventoryRequest request
    ) {
        User actor = requireActiveUser(principal.userId());
        RelocationSubmission sub = lockAndLoadSubmission(submissionId);

        // Conversion must be executed by the owning Shop Owner of the assigned shop
        if (!principal.roles().contains(RoleCode.SHOP_OWNER)
                || !sub.getAssignedShop().getProviderProfile().getUser().getId().equals(principal.userId())) {
            throw new RelocationAccessDeniedException(
                    "Only the owning Shop Owner of the assigned shop can convert this submission to inventory.");
        }

        if (sub.getConvertedRentalItem() != null) {
            throw new RelocationConflictException(
                    "This relocation submission has already been converted to shop inventory.");
        }

        if (sub.getStatus() != RelocationSubmissionStatus.SHOP_ACCEPTED) {
            throw new RelocationConflictException(
                    "Only submissions in SHOP_ACCEPTED status can be converted to shop inventory (current status: "
                            + sub.getStatus() + ").");
        }

        RelocationSubmissionStatus prev = sub.getStatus();
        stateMachine.assertCanTransition(prev, RelocationSubmissionStatus.COMPLETED);

        String itemName = normalizeOptional(request.itemName()) != null
                ? request.itemName().trim()
                : sub.getItemTitle();
        String itemDescription = normalizeOptional(request.itemDescription()) != null
                ? request.itemDescription().trim()
                : sub.getItemDescription();

        String baselineConditionNotes = buildConvertedConditionNotes(sub);
        ItemConditionRequest baselineCondition = new ItemConditionRequest(
                sub.getExistingDefects(),
                "Acquired from relocation submission " + sub.getSubmissionReference()
                        + " (reported condition: " + sub.getItemCondition() + ").",
                null,
                baselineConditionNotes
        );

        CreateRentalItemRequest createRequest = new CreateRentalItemRequest(
                RentalItemOwnerType.SHOP,
                sub.getAssignedShop().getId(),
                request.shopLocationId(),
                sub.getCategory().getId(),
                itemName,
                itemDescription,
                request.rentalRate().setScale(2, RoundingMode.HALF_UP),
                request.rentalRateUnit(),
                request.refundableDeposit().setScale(2, RoundingMode.HALF_UP),
                request.totalQuantity(),
                baselineCondition,
                null
        );

        // Reuse existing catalogue creation service (always creates in DRAFT status, never auto-published!)
        RentalItemResponse createdItem = rentalItemService.createItem(principal, createRequest);
        RentalItem rentalItemEntity = rentalItemRepository.getReferenceById(createdItem.id());

        sub.markConvertedToInventory(rentalItemEntity, actor);
        RelocationSubmission saved = submissionRepository.saveAndFlush(sub);

        String conversionNote = normalizeOptional(request.conversionNote());
        String auditNote = conversionNote != null
                ? "Converted to DRAFT shop catalogue item " + createdItem.id() + ": " + conversionNote
                : "Converted to DRAFT shop catalogue item " + createdItem.id() + ".";

        decisionRepository.saveAndFlush(new RelocationReviewDecision(
                saved,
                saved.getAssignedShop(),
                RelocationDecisionType.CONVERT_TO_INVENTORY,
                actor,
                auditNote,
                null
        ));
        historyRepository.saveAndFlush(new RelocationStatusHistory(
                saved,
                prev,
                RelocationSubmissionStatus.COMPLETED,
                actor,
                auditNote
        ));
        notificationPublisher.notifyRelocationCompleted(saved);

        return new InventoryConversionResponse(toDetailResponse(saved), createdItem);
    }

    // ==================== HELPERS ====================

    private RelocationSubmission lockAndLoadSubmission(UUID submissionId) {
        submissionRepository.findByIdForUpdate(submissionId)
                .orElseThrow(RelocationSubmissionNotFoundException::new);
        return submissionRepository.findWithDetailsById(submissionId)
                .orElseThrow(RelocationSubmissionNotFoundException::new);
    }

    private void withdrawPendingOffers(UUID submissionId, User actor, String note) {
        List<RelocationOffer> pending = offerRepository
                .findAllBySubmissionIdAndStatus(submissionId, RelocationOfferStatus.PENDING);
        for (RelocationOffer offer : pending) {
            offer.markWithdrawn(actor, note);
            offerRepository.saveAndFlush(offer);
        }
    }

    private List<RelocationSubmissionSummaryResponse> toSummaryList(List<RelocationSubmission> subs) {
        if (subs.isEmpty()) {
            return List.of();
        }
        List<UUID> ids = subs.stream().map(RelocationSubmission::getId).toList();
        Map<UUID, Long> countsBySub = imageRepository
                .findAllBySubmissionIdInOrderBySubmissionIdAscSortOrderAscUploadedAtAsc(ids)
                .stream()
                .collect(Collectors.groupingBy(
                        img -> img.getSubmission().getId(),
                        Collectors.counting()
                ));

        return subs.stream()
                .map(s -> RelocationSubmissionSummaryResponse.from(
                        s,
                        countsBySub.getOrDefault(s.getId(), 0L).intValue()
                ))
                .toList();
    }

    private RelocationSubmissionDetailResponse toDetailResponse(RelocationSubmission sub) {
        List<RelocationSubmissionImageResponse> images = imageRepository
                .findAllBySubmissionIdOrderBySortOrderAscUploadedAtAsc(sub.getId())
                .stream()
                .map(img -> RelocationSubmissionImageResponse.from(
                        img,
                        objectStorageService.generatePresignedGetUrl(img.getObjectKey())
                ))
                .toList();

        List<RelocationOfferResponse> offers = offerRepository
                .findAllBySubmissionIdOrderByCreatedAtDesc(sub.getId())
                .stream()
                .map(RelocationOfferResponse::from)
                .toList();

        List<RelocationReviewDecisionResponse> decisions = decisionRepository
                .findAllBySubmissionIdOrderByDecidedAtDesc(sub.getId())
                .stream()
                .map(RelocationReviewDecisionResponse::from)
                .toList();

        List<RelocationStatusHistoryResponse> history = historyRepository
                .findAllBySubmissionIdOrderByChangedAtAsc(sub.getId())
                .stream()
                .map(RelocationStatusHistoryResponse::from)
                .toList();

        return RelocationSubmissionDetailResponse.from(sub, images, offers, decisions, history);
    }

    private void assertCanView(AuthenticatedUserPrincipal principal, RelocationSubmission sub) {
        if (isAdmin(principal)) {
            return;
        }
        boolean isSeller = sub.getSellerUser().getId().equals(principal.userId());
        boolean isShopOwner = sub.getAssignedShop().getProviderProfile().getUser().getId()
                .equals(principal.userId());
        if (!isSeller && !isShopOwner) {
            throw new RelocationAccessDeniedException(
                    "You do not have permission to view this relocation submission.");
        }
    }

    private void assertOwningSeller(AuthenticatedUserPrincipal principal, RelocationSubmission sub) {
        if (!sub.getSellerUser().getId().equals(principal.userId())) {
            throw new RelocationAccessDeniedException(
                    "Only the owning relocation seller can perform this action.");
        }
    }

    private void assertAssignedShopOwnerOrAdmin(AuthenticatedUserPrincipal principal, RelocationSubmission sub) {
        if (isAdmin(principal)) {
            return;
        }
        boolean isShopOwner = principal.roles().contains(RoleCode.SHOP_OWNER)
                && sub.getAssignedShop().getProviderProfile().getUser().getId().equals(principal.userId());
        if (!isShopOwner) {
            throw new RelocationAccessDeniedException(
                    "Only the owning Shop Owner of the assigned shop can review this relocation submission.");
        }
    }

    private User requireActiveUser(UUID userId) {
        User user = userRepository.findWithRolesById(userId)
                .orElseThrow(() -> new RelocationAccessDeniedException("Account is not active."));
        if (!user.isActive()) {
            throw new RelocationAccessDeniedException("Inactive accounts cannot perform relocation actions.");
        }
        return user;
    }

    private static boolean isAdmin(AuthenticatedUserPrincipal principal) {
        return principal.roles().contains(RoleCode.ADMIN);
    }

    private static String generateSubmissionReference() {
        String datePart = LocalDate.now(ZoneOffset.UTC).format(REF_DATE_FORMAT);
        String randomPart = UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase(Locale.ROOT);
        return "REL-" + datePart + "-" + randomPart;
    }

    private static String buildConvertedConditionNotes(RelocationSubmission sub) {
        StringBuilder sb = new StringBuilder();
        if (sub.getBrandOrModel() != null) {
            sb.append("Brand/Model: ").append(sub.getBrandOrModel()).append(". ");
        }
        if (sub.getConditionNotes() != null) {
            sb.append(sub.getConditionNotes());
        }
        String result = sb.toString().trim();
        return result.isEmpty() ? null : result;
    }

    private static String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static RelocationSubmissionStatus parseOptionalStatus(String raw) {
        if (raw == null || raw.isBlank() || raw.equalsIgnoreCase("ALL")) {
            return null;
        }
        try {
            return RelocationSubmissionStatus.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new RelocationValidationException(
                    "Invalid relocation submission status filter.",
                    Map.of("status", "Unsupported relocation submission status.")
            );
        }
    }
}
