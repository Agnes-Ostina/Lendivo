package lk.lendivo.inspection.service;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lk.lendivo.catalogue.domain.ConditionRecordType;
import lk.lendivo.catalogue.domain.RentalItemCondition;
import lk.lendivo.catalogue.repository.RentalItemConditionRepository;
import lk.lendivo.catalogue.repository.RentalItemImageRepository;
import lk.lendivo.identity.domain.RoleCode;
import lk.lendivo.identity.domain.User;
import lk.lendivo.identity.repository.UserRepository;
import lk.lendivo.identity.security.AuthenticatedUserPrincipal;
import lk.lendivo.inspection.domain.AcknowledgementParty;
import lk.lendivo.inspection.domain.ConditionInspection;
import lk.lendivo.inspection.domain.InspectionAcknowledgement;
import lk.lendivo.inspection.domain.InspectionEvidence;
import lk.lendivo.inspection.domain.InspectionStatus;
import lk.lendivo.inspection.domain.InspectionType;
import lk.lendivo.inspection.exception.DuplicateAcknowledgementException;
import lk.lendivo.inspection.exception.DuplicateInspectionException;
import lk.lendivo.inspection.exception.InspectionAccessDeniedException;
import lk.lendivo.inspection.exception.InspectionNotFoundException;
import lk.lendivo.inspection.exception.InspectionValidationException;
import lk.lendivo.inspection.exception.InvalidInspectionTransitionException;
import lk.lendivo.inspection.repository.ConditionInspectionRepository;
import lk.lendivo.inspection.repository.InspectionAcknowledgementRepository;
import lk.lendivo.inspection.repository.InspectionEvidenceRepository;
import lk.lendivo.inspection.web.dto.AcknowledgeInspectionRequest;
import lk.lendivo.inspection.web.dto.BaselineConditionSnapshotResponse;
import lk.lendivo.inspection.web.dto.ConditionInspectionResponse;
import lk.lendivo.inspection.web.dto.CreateInspectionRequest;
import lk.lendivo.inspection.web.dto.InspectionAcknowledgementResponse;
import lk.lendivo.inspection.web.dto.InspectionEvidenceResponse;
import lk.lendivo.inspection.web.dto.UpdateInspectionRequest;
import lk.lendivo.reservation.domain.Reservation;
import lk.lendivo.reservation.domain.ReservationItem;
import lk.lendivo.reservation.domain.ReservationStatus;
import lk.lendivo.reservation.exception.ReservationNotFoundException;
import lk.lendivo.reservation.repository.ReservationItemRepository;
import lk.lendivo.reservation.repository.ReservationRepository;
import lk.lendivo.storage.ObjectStorageService;
import lk.lendivo.storage.StorageProperties;
import lk.lendivo.notification.service.WorkflowNotificationPublisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ConditionInspectionService {

    public static final int MAX_EVIDENCE_PER_INSPECTION = 10;

    private static final Logger log = LoggerFactory.getLogger(ConditionInspectionService.class);

    private static final Map<String, String> ALLOWED_CONTENT_TYPES = Map.of(
            "image/jpeg", "jpg",
            "image/png", "png",
            "image/webp", "webp"
    );

    private final ConditionInspectionRepository inspectionRepository;
    private final InspectionEvidenceRepository evidenceRepository;
    private final InspectionAcknowledgementRepository acknowledgementRepository;
    private final ReservationRepository reservationRepository;
    private final ReservationItemRepository reservationItemRepository;
    private final RentalItemConditionRepository rentalItemConditionRepository;
    private final RentalItemImageRepository rentalItemImageRepository;
    private final UserRepository userRepository;
    private final ObjectStorageService objectStorageService;
    private final StorageProperties storageProperties;
    private final WorkflowNotificationPublisher notificationPublisher;

    public ConditionInspectionService(
            ConditionInspectionRepository inspectionRepository,
            InspectionEvidenceRepository evidenceRepository,
            InspectionAcknowledgementRepository acknowledgementRepository,
            ReservationRepository reservationRepository,
            ReservationItemRepository reservationItemRepository,
            RentalItemConditionRepository rentalItemConditionRepository,
            RentalItemImageRepository rentalItemImageRepository,
            UserRepository userRepository,
            ObjectStorageService objectStorageService,
            StorageProperties storageProperties,
            WorkflowNotificationPublisher notificationPublisher
    ) {
        this.inspectionRepository = inspectionRepository;
        this.evidenceRepository = evidenceRepository;
        this.acknowledgementRepository = acknowledgementRepository;
        this.reservationRepository = reservationRepository;
        this.reservationItemRepository = reservationItemRepository;
        this.rentalItemConditionRepository = rentalItemConditionRepository;
        this.rentalItemImageRepository = rentalItemImageRepository;
        this.userRepository = userRepository;
        this.objectStorageService = objectStorageService;
        this.storageProperties = storageProperties;
        this.notificationPublisher = notificationPublisher;
    }

    @Transactional
    public ConditionInspectionResponse createInspection(
            AuthenticatedUserPrincipal principal,
            UUID reservationId,
            InspectionType inspectionType,
            CreateInspectionRequest request
    ) {
        User actor = requireActiveUser(principal.userId());
        Reservation reservation = loadReservationOrThrow(reservationId);
        assertCanManageInspection(principal, reservation);

        validateReservationStateForInspection(reservation, inspectionType);

        ReservationItem reservationItem = reservationItemRepository
                .findAllByReservationIdOrderByCreatedAtAsc(reservation.getId())
                .stream()
                .filter(ri -> ri.getRentalItem().getId().equals(request.rentalItemId()))
                .findFirst()
                .orElseThrow(() -> new InspectionValidationException(
                        "The specified rental item does not belong to this reservation.",
                        Map.of("rentalItemId", "Rental item is not part of this reservation.")
                ));

        if (inspectionRepository.existsByReservationIdAndRentalItemIdAndInspectionType(
                reservation.getId(),
                request.rentalItemId(),
                inspectionType
        )) {
            throw new DuplicateInspectionException(
                    "A " + inspectionType + " inspection already exists for this reservation and item.");
        }

        ConditionInspection inspection = new ConditionInspection(
                reservation,
                reservationItem,
                reservationItem.getRentalItem(),
                inspectionType,
                actor,
                normalizeOptional(request.observedCondition()),
                normalizeOptional(request.conditionNotes()),
                normalizeOptional(request.missingAccessories()),
                normalizeOptional(request.remarks())
        );

        ConditionInspection saved = inspectionRepository.saveAndFlush(inspection);
        return toDetailedResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<ConditionInspectionResponse> listInspections(
            AuthenticatedUserPrincipal principal,
            UUID reservationId,
            InspectionType typeFilter,
            UUID rentalItemIdFilter
    ) {
        requireActiveUser(principal.userId());
        Reservation reservation = loadReservationOrThrow(reservationId);
        assertParticipantOrAdmin(principal, reservation);

        List<ConditionInspection> inspections;
        if (typeFilter != null && rentalItemIdFilter != null) {
            inspections = inspectionRepository
                    .findByReservationIdAndRentalItemIdAndInspectionType(
                            reservation.getId(),
                            rentalItemIdFilter,
                            typeFilter)
                    .map(List::of)
                    .orElse(List.of());
        } else if (typeFilter != null) {
            inspections = inspectionRepository.findAllByReservationIdAndInspectionTypeOrderByCreatedAtAsc(
                    reservation.getId(),
                    typeFilter);
        } else {
            inspections = inspectionRepository.findAllByReservationIdOrderByCreatedAtAsc(reservation.getId());
        }

        if (inspections.isEmpty()) {
            return List.of();
        }

        return toDetailedResponses(inspections);
    }

    @Transactional(readOnly = true)
    public ConditionInspectionResponse getInspection(
            AuthenticatedUserPrincipal principal,
            UUID reservationId,
            UUID inspectionId
    ) {
        requireActiveUser(principal.userId());
        ConditionInspection inspection = loadInspectionOrThrow(reservationId, inspectionId);
        assertParticipantOrAdmin(principal, inspection.getReservation());
        return toDetailedResponse(inspection);
    }

    @Transactional
    public ConditionInspectionResponse updateInspection(
            AuthenticatedUserPrincipal principal,
            UUID reservationId,
            UUID inspectionId,
            UpdateInspectionRequest request
    ) {
        requireActiveUser(principal.userId());
        ConditionInspection inspection = loadInspectionOrThrow(reservationId, inspectionId);
        assertCanManageInspection(principal, inspection.getReservation());

        if (!inspection.getStatus().isEditable()) {
            throw new InvalidInspectionTransitionException(
                    "Completed inspections cannot be modified.");
        }

        inspection.updateDetails(
                normalizeOptional(request.observedCondition()),
                normalizeOptional(request.conditionNotes()),
                normalizeOptional(request.missingAccessories()),
                normalizeOptional(request.remarks())
        );

        ConditionInspection saved = inspectionRepository.saveAndFlush(inspection);
        return toDetailedResponse(saved);
    }

    @Transactional
    public List<InspectionEvidenceResponse> uploadEvidence(
            AuthenticatedUserPrincipal principal,
            UUID reservationId,
            UUID inspectionId,
            List<MultipartFile> files,
            String caption
    ) {
        User actor = requireActiveUser(principal.userId());
        ConditionInspection inspection = loadInspectionOrThrow(reservationId, inspectionId);
        assertParticipantOrAdmin(principal, inspection.getReservation());

        if (!inspection.getStatus().isEditable()) {
            throw new InvalidInspectionTransitionException(
                    "Cannot upload evidence to a completed inspection.");
        }

        if (files == null || files.isEmpty()) {
            throw new InspectionValidationException(
                    "Select at least one photo file to upload.",
                    Map.of("files", "At least one image file is required.")
            );
        }

        long existingCount = evidenceRepository.countByInspectionId(inspection.getId());
        if (existingCount + files.size() > MAX_EVIDENCE_PER_INSPECTION) {
            throw new InspectionValidationException(
                    "An inspection can have at most " + MAX_EVIDENCE_PER_INSPECTION + " evidence photos.",
                    Map.of("files", "Maximum of " + MAX_EVIDENCE_PER_INSPECTION + " photos allowed per inspection.")
            );
        }

        String normalizedCaption = normalizeOptional(caption);
        if (normalizedCaption != null && normalizedCaption.length() > 300) {
            throw new InspectionValidationException(
                    "Evidence caption must not exceed 300 characters.",
                    Map.of("caption", "Caption must not exceed 300 characters.")
            );
        }

        List<ValidatedImage> validatedImages = new ArrayList<>(files.size());
        for (MultipartFile file : files) {
            validatedImages.add(validateImageFile(file));
        }

        List<String> uploadedKeys = new ArrayList<>();
        List<InspectionEvidenceResponse> responses = new ArrayList<>();

        try {
            for (ValidatedImage img : validatedImages) {
                String objectKey = "inspections/" + reservationId + "/" + inspection.getId()
                        + "/" + UUID.randomUUID() + "." + img.extension();
                objectStorageService.putObject(objectKey, img.bytes(), img.contentType());
                uploadedKeys.add(objectKey);

                InspectionEvidence entity = new InspectionEvidence(
                        inspection,
                        objectKey,
                        img.sanitizedFilename(),
                        img.contentType(),
                        img.bytes().length,
                        normalizedCaption,
                        actor
                );
                InspectionEvidence saved = evidenceRepository.saveAndFlush(entity);
                String accessUrl = objectStorageService.generatePresignedGetUrl(saved.getObjectKey());
                responses.add(InspectionEvidenceResponse.from(saved, accessUrl));
            }

            inspection.markInProgress();
            inspectionRepository.saveAndFlush(inspection);
            return responses;
        } catch (RuntimeException ex) {
            for (String uploadedKey : uploadedKeys) {
                try {
                    objectStorageService.deleteObject(uploadedKey);
                } catch (RuntimeException cleanupEx) {
                    log.warn("Failed to clean up orphaned inspection object key '{}'", uploadedKey, cleanupEx);
                }
            }
            throw ex;
        }
    }

    @Transactional(readOnly = true)
    public List<InspectionEvidenceResponse> listEvidence(
            AuthenticatedUserPrincipal principal,
            UUID reservationId,
            UUID inspectionId
    ) {
        requireActiveUser(principal.userId());
        ConditionInspection inspection = loadInspectionOrThrow(reservationId, inspectionId);
        assertParticipantOrAdmin(principal, inspection.getReservation());

        return evidenceRepository.findAllByInspectionIdOrderByUploadedAtAsc(inspection.getId())
                .stream()
                .map(ev -> InspectionEvidenceResponse.from(
                        ev,
                        objectStorageService.generatePresignedGetUrl(ev.getObjectKey())))
                .toList();
    }

    @Transactional
    public ConditionInspectionResponse completeInspection(
            AuthenticatedUserPrincipal principal,
            UUID reservationId,
            UUID inspectionId
    ) {
        User actor = requireActiveUser(principal.userId());
        ConditionInspection inspection = loadInspectionOrThrow(reservationId, inspectionId);
        assertCanManageInspection(principal, inspection.getReservation());

        if (inspection.getStatus() == InspectionStatus.COMPLETED) {
            throw new InvalidInspectionTransitionException("Inspection is already completed.");
        }
        if (inspection.getStatus() != InspectionStatus.IN_PROGRESS) {
            throw new InvalidInspectionTransitionException(
                    "Inspection must be in IN_PROGRESS status with condition details and photo evidence before completion.");
        }
        if (!inspection.hasRequiredConditionNotes()) {
            throw new InspectionValidationException(
                    "Record the observed condition or condition notes before completing the inspection.",
                    Map.of("observedCondition", "Condition observations are required to complete the inspection.")
            );
        }

        long evidenceCount = evidenceRepository.countByInspectionId(inspection.getId());
        if (evidenceCount < 1) {
            throw new InspectionValidationException(
                    "At least one condition photo must be uploaded before completing the inspection.",
                    Map.of("evidence", "Upload at least one photo as condition evidence.")
            );
        }

        inspection.complete(actor);
        ConditionInspection saved = inspectionRepository.saveAndFlush(inspection);
        return toDetailedResponse(saved);
    }

    @Transactional
    public ConditionInspectionResponse acknowledgeAsCustomer(
            AuthenticatedUserPrincipal principal,
            UUID reservationId,
            UUID inspectionId,
            AcknowledgeInspectionRequest request
    ) {
        User actor = requireActiveUser(principal.userId());
        ConditionInspection inspection = loadInspectionOrThrow(reservationId, inspectionId);
        if (!inspection.getReservation().getCustomer().getId().equals(principal.userId())) {
            throw new InspectionAccessDeniedException(
                    "Only the customer associated with this reservation can submit a customer acknowledgement.");
        }
        return recordAcknowledgement(inspection, AcknowledgementParty.CUSTOMER, actor, request);
    }

    @Transactional
    public ConditionInspectionResponse acknowledgeAsProvider(
            AuthenticatedUserPrincipal principal,
            UUID reservationId,
            UUID inspectionId,
            AcknowledgeInspectionRequest request
    ) {
        User actor = requireActiveUser(principal.userId());
        ConditionInspection inspection = loadInspectionOrThrow(reservationId, inspectionId);
        if (!inspection.getReservation().getProviderUser().getId().equals(principal.userId())) {
            throw new InspectionAccessDeniedException(
                    "Only the provider associated with this reservation can submit a provider acknowledgement.");
        }
        return recordAcknowledgement(inspection, AcknowledgementParty.PROVIDER, actor, request);
    }

    private ConditionInspectionResponse recordAcknowledgement(
            ConditionInspection inspection,
            AcknowledgementParty party,
            User actor,
            AcknowledgeInspectionRequest request
    ) {
        if (inspection.getStatus() != InspectionStatus.COMPLETED) {
            throw new InvalidInspectionTransitionException(
                    "Inspection must be completed before recording an acknowledgement.");
        }
        if (acknowledgementRepository.existsByInspectionIdAndParty(inspection.getId(), party)) {
            throw new DuplicateAcknowledgementException(
                    party + " acknowledgement has already been recorded for this inspection.");
        }

        String note = request == null ? null : normalizeOptional(request.note());
        acknowledgementRepository.saveAndFlush(new InspectionAcknowledgement(inspection, party, actor, note));
        notificationPublisher.notifyInspectionAcknowledged(inspection, party);
        return toDetailedResponse(inspection);
    }

    private void validateReservationStateForInspection(Reservation reservation, InspectionType type) {
        ReservationStatus status = reservation.getStatus();
        if (status == ReservationStatus.CANCELLED) {
            throw new InvalidInspectionTransitionException(
                    "Cannot create condition inspections for a cancelled reservation.");
        }
        if (type == InspectionType.RETURN
                && (status == ReservationStatus.RESERVED || status == ReservationStatus.ADVANCE_PAID)) {
            throw new InvalidInspectionTransitionException(
                    "Return inspection can only be created once the item has been rented.");
        }
    }

    private List<ConditionInspectionResponse> toDetailedResponses(List<ConditionInspection> inspections) {
        List<UUID> inspectionIds = inspections.stream().map(ConditionInspection::getId).toList();

        Map<UUID, List<InspectionEvidenceResponse>> evidenceByInspection = evidenceRepository
                .findAllByInspectionIdInOrderByInspectionIdAscUploadedAtAsc(inspectionIds)
                .stream()
                .collect(Collectors.groupingBy(
                        ev -> ev.getInspection().getId(),
                        Collectors.mapping(
                                ev -> InspectionEvidenceResponse.from(
                                        ev,
                                        objectStorageService.generatePresignedGetUrl(ev.getObjectKey())),
                                Collectors.toList())
                ));

        Map<UUID, List<InspectionAcknowledgement>> acksByInspection = acknowledgementRepository
                .findAllByInspectionIdInOrderByInspectionIdAscAcknowledgedAtAsc(inspectionIds)
                .stream()
                .collect(Collectors.groupingBy(ack -> ack.getInspection().getId()));

        List<ConditionInspectionResponse> results = new ArrayList<>(inspections.size());
        for (ConditionInspection inspection : inspections) {
            List<InspectionAcknowledgement> acks = acksByInspection.getOrDefault(inspection.getId(), List.of());
            InspectionAcknowledgementResponse customerAck = findPartyAck(acks, AcknowledgementParty.CUSTOMER);
            InspectionAcknowledgementResponse providerAck = findPartyAck(acks, AcknowledgementParty.PROVIDER);
            BaselineConditionSnapshotResponse baseline = loadBaselineSnapshot(inspection.getRentalItem().getId());

            results.add(ConditionInspectionResponse.from(
                    inspection,
                    baseline,
                    evidenceByInspection.getOrDefault(inspection.getId(), List.of()),
                    customerAck,
                    providerAck
            ));
        }
        return results;
    }

    private ConditionInspectionResponse toDetailedResponse(ConditionInspection inspection) {
        List<InspectionEvidenceResponse> evidence = evidenceRepository
                .findAllByInspectionIdOrderByUploadedAtAsc(inspection.getId())
                .stream()
                .map(ev -> InspectionEvidenceResponse.from(
                        ev,
                        objectStorageService.generatePresignedGetUrl(ev.getObjectKey())))
                .toList();

        List<InspectionAcknowledgement> acks = acknowledgementRepository
                .findAllByInspectionIdOrderByAcknowledgedAtAsc(inspection.getId());

        BaselineConditionSnapshotResponse baseline = loadBaselineSnapshot(inspection.getRentalItem().getId());

        return ConditionInspectionResponse.from(
                inspection,
                baseline,
                evidence,
                findPartyAck(acks, AcknowledgementParty.CUSTOMER),
                findPartyAck(acks, AcknowledgementParty.PROVIDER)
        );
    }

    private BaselineConditionSnapshotResponse loadBaselineSnapshot(UUID rentalItemId) {
        RentalItemCondition baseline = rentalItemConditionRepository
                .findByRentalItemIdAndRecordType(rentalItemId, ConditionRecordType.BASELINE)
                .orElse(null);

        List<BaselineConditionSnapshotResponse.BaselinePhoto> photos = rentalItemImageRepository
                .findAllByRentalItemIdOrderBySortOrderAscUploadedAtAsc(rentalItemId)
                .stream()
                .map(img -> new BaselineConditionSnapshotResponse.BaselinePhoto(
                        img.getId(),
                        img.getOriginalFilename(),
                        objectStorageService.generatePresignedGetUrl(img.getObjectKey())))
                .toList();

        return new BaselineConditionSnapshotResponse(
                baseline != null ? baseline.getPreExistingDamage() : null,
                baseline != null ? baseline.getWearAndTear() : null,
                baseline != null ? baseline.getMissingAccessories() : null,
                baseline != null ? baseline.getSpecialNotes() : null,
                photos
        );
    }

    private static InspectionAcknowledgementResponse findPartyAck(
            List<InspectionAcknowledgement> acks,
            AcknowledgementParty party
    ) {
        return acks.stream()
                .filter(ack -> ack.getParty() == party)
                .findFirst()
                .map(InspectionAcknowledgementResponse::from)
                .orElse(null);
    }

    private Reservation loadReservationOrThrow(UUID reservationId) {
        return reservationRepository.findWithDetailsById(reservationId)
                .orElseThrow(ReservationNotFoundException::new);
    }

    private ConditionInspection loadInspectionOrThrow(UUID reservationId, UUID inspectionId) {
        return inspectionRepository.findWithDetailsByIdAndReservationId(inspectionId, reservationId)
                .orElseThrow(InspectionNotFoundException::new);
    }

    private void assertParticipantOrAdmin(AuthenticatedUserPrincipal principal, Reservation reservation) {
        if (isAdmin(principal)) {
            return;
        }
        boolean isCustomer = reservation.getCustomer().getId().equals(principal.userId());
        boolean isProvider = reservation.getProviderUser().getId().equals(principal.userId());
        if (!isCustomer && !isProvider) {
            throw new InspectionAccessDeniedException(
                    "You do not have permission to access inspections for this reservation.");
        }
    }

    private void assertCanManageInspection(AuthenticatedUserPrincipal principal, Reservation reservation) {
        if (isAdmin(principal)) {
            return;
        }
        if (!reservation.getProviderUser().getId().equals(principal.userId())) {
            throw new InspectionAccessDeniedException(
                    "Only the provider associated with this reservation can create, edit, or complete inspections.");
        }
    }

    private User requireActiveUser(UUID userId) {
        User user = userRepository.findWithRolesById(userId)
                .orElseThrow(() -> new InspectionAccessDeniedException("Account is not active."));
        if (!user.isActive()) {
            throw new InspectionAccessDeniedException("Inactive accounts cannot access condition inspections.");
        }
        return user;
    }

    private static boolean isAdmin(AuthenticatedUserPrincipal principal) {
        return principal.roles().contains(RoleCode.ADMIN);
    }

    private ValidatedImage validateImageFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new InspectionValidationException(
                    "Uploaded photo file must not be empty.",
                    Map.of("files", "Image file cannot be empty.")
            );
        }

        long maxBytes = storageProperties.getMaxImageSizeBytes();
        if (file.getSize() > maxBytes) {
            long maxMb = Math.max(1L, maxBytes / (1024L * 1024L));
            throw new InspectionValidationException(
                    "Image file exceeds the maximum allowed size of " + maxMb + " MB.",
                    Map.of("files", "Each photo must be " + maxMb + " MB or smaller.")
            );
        }

        String declaredType = file.getContentType() == null
                ? ""
                : file.getContentType().trim().toLowerCase(Locale.ROOT);
        String extension = ALLOWED_CONTENT_TYPES.get(declaredType);
        if (extension == null) {
            throw new InspectionValidationException(
                    "Unsupported file type. Only JPEG, PNG, and WebP images are allowed.",
                    Map.of("files", "Allowed image formats: JPEG, PNG, and WebP.")
            );
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new InspectionValidationException(
                    "Unable to read uploaded photo file.",
                    Map.of("files", "Unable to read uploaded photo file.")
            );
        }

        if (bytes.length == 0 || bytes.length > maxBytes) {
            throw new InspectionValidationException(
                    "Uploaded image size is out of allowed bounds.",
                    Map.of("files", "Image size is invalid.")
            );
        }

        if (!matchesImageMagicBytes(bytes, declaredType)) {
            throw new InspectionValidationException(
                    "File content does not match a valid JPEG, PNG, or WebP image.",
                    Map.of("files", "Uploaded file content is not a valid image.")
            );
        }

        String sanitizedFilename = sanitizeFilename(file.getOriginalFilename(), extension);
        return new ValidatedImage(bytes, declaredType, extension, sanitizedFilename);
    }

    private static boolean matchesImageMagicBytes(byte[] bytes, String contentType) {
        return switch (contentType) {
            case "image/jpeg" -> bytes.length >= 3
                    && (bytes[0] & 0xFF) == 0xFF
                    && (bytes[1] & 0xFF) == 0xD8
                    && (bytes[2] & 0xFF) == 0xFF;
            case "image/png" -> bytes.length >= 8
                    && (bytes[0] & 0xFF) == 0x89
                    && bytes[1] == 0x50
                    && bytes[2] == 0x4E
                    && bytes[3] == 0x47
                    && bytes[4] == 0x0D
                    && bytes[5] == 0x0A
                    && bytes[6] == 0x1A
                    && bytes[7] == 0x0A;
            case "image/webp" -> bytes.length >= 12
                    && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                    && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P';
            default -> false;
        };
    }

    private static String sanitizeFilename(String originalFilename, String fallbackExtension) {
        if (originalFilename == null || originalFilename.isBlank()) {
            return "evidence." + fallbackExtension;
        }
        String normalized = originalFilename.replace('\\', '/');
        int lastSlash = normalized.lastIndexOf('/');
        String baseName = lastSlash >= 0 ? normalized.substring(lastSlash + 1) : normalized;
        String cleaned = baseName.replaceAll("[^A-Za-z0-9._\\- ]", "_").trim();
        if (cleaned.isEmpty()) {
            return "evidence." + fallbackExtension;
        }
        return cleaned.length() > 255 ? cleaned.substring(0, 255) : cleaned;
    }

    private static String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private record ValidatedImage(
            byte[] bytes,
            String contentType,
            String extension,
            String sanitizedFilename
    ) {
    }
}
