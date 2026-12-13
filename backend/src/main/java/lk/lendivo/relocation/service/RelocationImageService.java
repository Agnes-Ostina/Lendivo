package lk.lendivo.relocation.service;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import lk.lendivo.identity.domain.RoleCode;
import lk.lendivo.identity.domain.User;
import lk.lendivo.identity.repository.UserRepository;
import lk.lendivo.identity.security.AuthenticatedUserPrincipal;
import lk.lendivo.relocation.domain.RelocationSubmission;
import lk.lendivo.relocation.domain.RelocationSubmissionImage;
import lk.lendivo.relocation.exception.RelocationAccessDeniedException;
import lk.lendivo.relocation.exception.RelocationConflictException;
import lk.lendivo.relocation.exception.RelocationImageNotFoundException;
import lk.lendivo.relocation.exception.RelocationSubmissionNotFoundException;
import lk.lendivo.relocation.exception.RelocationValidationException;
import lk.lendivo.relocation.repository.RelocationSubmissionImageRepository;
import lk.lendivo.relocation.repository.RelocationSubmissionRepository;
import lk.lendivo.relocation.web.dto.RelocationSubmissionImageResponse;
import lk.lendivo.storage.ObjectStorageService;
import lk.lendivo.storage.StorageProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class RelocationImageService {

    public static final int MAX_IMAGES_PER_SUBMISSION = 8;

    private static final Logger log = LoggerFactory.getLogger(RelocationImageService.class);
    private static final Map<String, String> ALLOWED_CONTENT_TYPES = Map.of(
            "image/jpeg", "jpg",
            "image/png", "png",
            "image/webp", "webp"
    );

    private final RelocationSubmissionRepository submissionRepository;
    private final RelocationSubmissionImageRepository imageRepository;
    private final UserRepository userRepository;
    private final ObjectStorageService objectStorageService;
    private final StorageProperties storageProperties;

    public RelocationImageService(
            RelocationSubmissionRepository submissionRepository,
            RelocationSubmissionImageRepository imageRepository,
            UserRepository userRepository,
            ObjectStorageService objectStorageService,
            StorageProperties storageProperties
    ) {
        this.submissionRepository = submissionRepository;
        this.imageRepository = imageRepository;
        this.userRepository = userRepository;
        this.objectStorageService = objectStorageService;
        this.storageProperties = storageProperties;
    }

    @Transactional
    public List<RelocationSubmissionImageResponse> uploadImages(
            AuthenticatedUserPrincipal principal,
            UUID submissionId,
            List<MultipartFile> files
    ) {
        User actor = requireActiveUser(principal.userId());
        RelocationSubmission sub = submissionRepository.findWithDetailsById(submissionId)
                .orElseThrow(RelocationSubmissionNotFoundException::new);

        if (!sub.getSellerUser().getId().equals(actor.getId())) {
            throw new RelocationAccessDeniedException(
                    "Only the owning relocation seller can upload images to this submission.");
        }
        if (!sub.getStatus().isSellerEditable()) {
            throw new RelocationConflictException(
                    "Images can only be uploaded when the submission is in SUBMITTED, MORE_INFORMATION_REQUIRED, or INFORMATION_PROVIDED status.");
        }
        if (files == null || files.isEmpty()) {
            throw new RelocationValidationException(
                    "Select at least one image file to upload.",
                    Map.of("files", "At least one image file is required.")
            );
        }

        long existingCount = imageRepository.countBySubmissionId(sub.getId());
        if (existingCount + files.size() > MAX_IMAGES_PER_SUBMISSION) {
            throw new RelocationValidationException(
                    "A submission can have at most " + MAX_IMAGES_PER_SUBMISSION + " images.",
                    Map.of("files", "Maximum of " + MAX_IMAGES_PER_SUBMISSION + " images allowed.")
            );
        }

        List<ValidatedImage> validated = new ArrayList<>(files.size());
        for (MultipartFile file : files) {
            validated.add(validateImageFile(file));
        }

        List<String> uploadedKeys = new ArrayList<>();
        List<RelocationSubmissionImageResponse> responses = new ArrayList<>();
        int nextSort = (int) existingCount;

        try {
            for (ValidatedImage img : validated) {
                String objectKey = "relocation-submissions/" + sub.getId() + "/" + UUID.randomUUID() + "." + img.extension();
                objectStorageService.putObject(objectKey, img.bytes(), img.contentType());
                uploadedKeys.add(objectKey);

                RelocationSubmissionImage saved = imageRepository.saveAndFlush(new RelocationSubmissionImage(
                        sub,
                        objectKey,
                        img.sanitizedFilename(),
                        img.contentType(),
                        img.bytes().length,
                        nextSort++,
                        actor
                ));
                String accessUrl = objectStorageService.generatePresignedGetUrl(saved.getObjectKey());
                responses.add(RelocationSubmissionImageResponse.from(saved, accessUrl));
            }
            return responses;
        } catch (RuntimeException ex) {
            for (String key : uploadedKeys) {
                try {
                    objectStorageService.deleteObject(key);
                } catch (RuntimeException cleanupEx) {
                    log.warn("Failed to clean up orphaned relocation image key '{}'", key, cleanupEx);
                }
            }
            throw ex;
        }
    }

    @Transactional
    public void deleteImage(
            AuthenticatedUserPrincipal principal,
            UUID submissionId,
            UUID imageId
    ) {
        User actor = requireActiveUser(principal.userId());
        RelocationSubmission sub = submissionRepository.findWithDetailsById(submissionId)
                .orElseThrow(RelocationSubmissionNotFoundException::new);

        if (!sub.getSellerUser().getId().equals(actor.getId())
                && !principal.roles().contains(RoleCode.ADMIN)) {
            throw new RelocationAccessDeniedException(
                    "Only the owning relocation seller can delete submission images.");
        }
        if (!sub.getStatus().isSellerEditable()) {
            throw new RelocationConflictException(
                    "Images cannot be removed after the submission has progressed past review/info updates.");
        }

        RelocationSubmissionImage image = imageRepository.findByIdAndSubmissionId(imageId, submissionId)
                .orElseThrow(RelocationImageNotFoundException::new);

        String objectKey = image.getObjectKey();
        imageRepository.delete(image);
        imageRepository.flush();
        try {
            objectStorageService.deleteObject(objectKey);
        } catch (RuntimeException ex) {
            log.warn("Relocation image '{}' removed from DB but Silo deletion failed", objectKey, ex);
        }
    }

    @Transactional(readOnly = true)
    public List<RelocationSubmissionImageResponse> listAuthorizedImages(
            AuthenticatedUserPrincipal principal,
            UUID submissionId
    ) {
        requireActiveUser(principal.userId());
        RelocationSubmission sub = submissionRepository.findWithDetailsById(submissionId)
                .orElseThrow(RelocationSubmissionNotFoundException::new);

        boolean isAdmin = principal.roles().contains(RoleCode.ADMIN);
        boolean isSeller = sub.getSellerUser().getId().equals(principal.userId());
        boolean isAssignedShopOwner = sub.getAssignedShop().getProviderProfile().getUser().getId()
                .equals(principal.userId());
        if (!isAdmin && !isSeller && !isAssignedShopOwner) {
            throw new RelocationAccessDeniedException(
                    "You do not have permission to view images for this relocation submission.");
        }

        return imageRepository.findAllBySubmissionIdOrderBySortOrderAscUploadedAtAsc(sub.getId())
                .stream()
                .map(img -> RelocationSubmissionImageResponse.from(
                        img,
                        objectStorageService.generatePresignedGetUrl(img.getObjectKey())
                ))
                .toList();
    }

    private ValidatedImage validateImageFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new RelocationValidationException(
                    "Uploaded image file cannot be empty.",
                    Map.of("files", "Empty image files are not allowed.")
            );
        }
        long maxSize = storageProperties.getMaxImageSizeBytes();
        if (file.getSize() > maxSize) {
            throw new RelocationValidationException(
                    "Image file exceeds the maximum allowed size of " + (maxSize / (1024 * 1024)) + " MB.",
                    Map.of("files", "Each image must be at most " + (maxSize / (1024 * 1024)) + " MB.")
            );
        }
        String rawType = file.getContentType();
        String normalizedType = rawType == null ? "" : rawType.trim().toLowerCase(Locale.ROOT);
        if (!ALLOWED_CONTENT_TYPES.containsKey(normalizedType)) {
            throw new RelocationValidationException(
                    "Unsupported image format. Only JPEG, PNG, and WebP images are allowed.",
                    Map.of("files", "Only JPEG, PNG, and WebP images are supported.")
            );
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new RelocationValidationException(
                    "Unable to read uploaded image file.",
                    Map.of("files", "Uploaded image could not be read.")
            );
        }

        if (!matchesMagicBytes(bytes, normalizedType)) {
            throw new RelocationValidationException(
                    "Uploaded file content does not match its declared image type.",
                    Map.of("files", "File content must be a valid JPEG, PNG, or WebP image.")
            );
        }

        String orig = file.getOriginalFilename();
        String sanitized = (orig == null || orig.isBlank())
                ? "relocation-photo." + ALLOWED_CONTENT_TYPES.get(normalizedType)
                : orig.replaceAll("[^a-zA-Z0-9._-]", "_");
        if (sanitized.length() > 200) {
            sanitized = sanitized.substring(sanitized.length() - 200);
        }

        return new ValidatedImage(bytes, normalizedType, ALLOWED_CONTENT_TYPES.get(normalizedType), sanitized);
    }

    private static boolean matchesMagicBytes(byte[] bytes, String contentType) {
        if (bytes.length < 12) {
            return false;
        }
        return switch (contentType) {
            case "image/jpeg" -> (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF;
            case "image/png" -> (bytes[0] & 0xFF) == 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4E && bytes[3] == 0x47;
            case "image/webp" -> bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                    && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P';
            default -> false;
        };
    }

    private User requireActiveUser(UUID userId) {
        User user = userRepository.findWithRolesById(userId)
                .orElseThrow(() -> new RelocationAccessDeniedException("Account is not active."));
        if (!user.isActive()) {
            throw new RelocationAccessDeniedException("Inactive accounts cannot perform relocation actions.");
        }
        return user;
    }

    private record ValidatedImage(byte[] bytes, String contentType, String extension, String sanitizedFilename) {
    }
}
