package lk.lendivo.catalogue.service;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import lk.lendivo.catalogue.domain.RentalItem;
import lk.lendivo.catalogue.domain.RentalItemImage;
import lk.lendivo.catalogue.exception.RentalItemImageNotFoundException;
import lk.lendivo.catalogue.exception.RentalItemValidationException;
import lk.lendivo.catalogue.repository.RentalItemImageRepository;
import lk.lendivo.catalogue.web.dto.RentalItemImageResponse;
import lk.lendivo.identity.security.AuthenticatedUserPrincipal;
import lk.lendivo.storage.ObjectStorageService;
import lk.lendivo.storage.StorageProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class RentalItemImageService {

    public static final int MAX_IMAGES_PER_ITEM = 8;

    private static final Logger log = LoggerFactory.getLogger(RentalItemImageService.class);

    private static final Map<String, String> ALLOWED_CONTENT_TYPES = Map.of(
            "image/jpeg", "jpg",
            "image/png", "png",
            "image/webp", "webp"
    );

    private final RentalItemService rentalItemService;
    private final RentalItemImageRepository imageRepository;
    private final ObjectStorageService objectStorageService;
    private final StorageProperties storageProperties;

    public RentalItemImageService(
            RentalItemService rentalItemService,
            RentalItemImageRepository imageRepository,
            ObjectStorageService objectStorageService,
            StorageProperties storageProperties
    ) {
        this.rentalItemService = rentalItemService;
        this.imageRepository = imageRepository;
        this.objectStorageService = objectStorageService;
        this.storageProperties = storageProperties;
    }

    @Transactional
    public List<RentalItemImageResponse> uploadImages(
            AuthenticatedUserPrincipal principal,
            UUID itemId,
            List<MultipartFile> files
    ) {
        RentalItem item = rentalItemService.getOwnedItemForMutation(principal, itemId);

        if (files == null || files.isEmpty()) {
            throw new RentalItemValidationException(
                    "Select at least one image file to upload.",
                    Map.of("files", "At least one image file is required.")
            );
        }

        long existingCount = imageRepository.countByRentalItemId(item.getId());
        if (existingCount + files.size() > MAX_IMAGES_PER_ITEM) {
            throw new RentalItemValidationException(
                    "An item can have at most " + MAX_IMAGES_PER_ITEM + " images.",
                    Map.of("files", "Maximum of " + MAX_IMAGES_PER_ITEM + " images allowed per item.")
            );
        }

        List<ValidatedImage> validatedImages = new ArrayList<>(files.size());
        for (MultipartFile file : files) {
            validatedImages.add(validateImageFile(file));
        }

        List<String> uploadedKeys = new ArrayList<>();
        List<RentalItemImageResponse> responses = new ArrayList<>();
        int nextSortOrder = (int) existingCount;

        try {
            for (ValidatedImage img : validatedImages) {
                String objectKey = "rental-items/" + item.getId() + "/" + UUID.randomUUID() + "." + img.extension();
                objectStorageService.putObject(objectKey, img.bytes(), img.contentType());
                uploadedKeys.add(objectKey);

                RentalItemImage entity = new RentalItemImage(
                        item,
                        objectKey,
                        img.sanitizedFilename(),
                        img.contentType(),
                        img.bytes().length,
                        nextSortOrder++
                );
                RentalItemImage saved = imageRepository.saveAndFlush(entity);
                String accessUrl = objectStorageService.generatePresignedGetUrl(saved.getObjectKey());
                responses.add(RentalItemImageResponse.from(saved, accessUrl));
            }
            return responses;
        } catch (RuntimeException ex) {
            for (String uploadedKey : uploadedKeys) {
                try {
                    objectStorageService.deleteObject(uploadedKey);
                } catch (RuntimeException cleanupEx) {
                    log.warn("Failed to clean up orphaned object key '{}' after upload failure", uploadedKey, cleanupEx);
                }
            }
            throw ex;
        }
    }

    @Transactional(readOnly = true)
    public List<RentalItemImageResponse> listImages(AuthenticatedUserPrincipal principal, UUID itemId) {
        RentalItem item = rentalItemService.getAuthorizedItemForRead(principal, itemId);
        return imageRepository.findAllByRentalItemIdOrderBySortOrderAscUploadedAtAsc(item.getId())
                .stream()
                .map(img -> RentalItemImageResponse.from(
                        img,
                        objectStorageService.generatePresignedGetUrl(img.getObjectKey())))
                .toList();
    }

    @Transactional
    public void deleteImage(AuthenticatedUserPrincipal principal, UUID itemId, UUID imageId) {
        RentalItem item = rentalItemService.getOwnedItemForMutation(principal, itemId);
        RentalItemImage image = imageRepository.findByIdAndRentalItemId(imageId, item.getId())
                .orElseThrow(RentalItemImageNotFoundException::new);

        String objectKey = image.getObjectKey();
        imageRepository.delete(image);
        imageRepository.flush();
        objectStorageService.deleteObject(objectKey);
    }

    private ValidatedImage validateImageFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new RentalItemValidationException(
                    "Uploaded image file must not be empty.",
                    Map.of("files", "Image file cannot be empty.")
            );
        }

        long maxBytes = storageProperties.getMaxImageSizeBytes();
        if (file.getSize() > maxBytes) {
            long maxMb = Math.max(1L, maxBytes / (1024L * 1024L));
            throw new RentalItemValidationException(
                    "Image file exceeds the maximum allowed size of " + maxMb + " MB.",
                    Map.of("files", "Each image must be " + maxMb + " MB or smaller.")
            );
        }

        String declaredType = file.getContentType() == null
                ? ""
                : file.getContentType().trim().toLowerCase(Locale.ROOT);
        String extension = ALLOWED_CONTENT_TYPES.get(declaredType);
        if (extension == null) {
            throw new RentalItemValidationException(
                    "Unsupported file type. Only JPEG, PNG, and WebP images are allowed.",
                    Map.of("files", "Allowed image formats: JPEG, PNG, and WebP.")
            );
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new RentalItemValidationException(
                    "Unable to read uploaded image file.",
                    Map.of("files", "Unable to read uploaded image file.")
            );
        }

        if (bytes.length == 0 || bytes.length > maxBytes) {
            throw new RentalItemValidationException(
                    "Uploaded image size is out of allowed bounds.",
                    Map.of("files", "Image size is invalid.")
            );
        }

        if (!matchesImageMagicBytes(bytes, declaredType)) {
            throw new RentalItemValidationException(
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
            return "image." + fallbackExtension;
        }
        String normalized = originalFilename.replace('\\', '/');
        int lastSlash = normalized.lastIndexOf('/');
        String baseName = lastSlash >= 0 ? normalized.substring(lastSlash + 1) : normalized;
        String cleaned = baseName.replaceAll("[^A-Za-z0-9._\\- ]", "_").trim();
        if (cleaned.isEmpty()) {
            return "image." + fallbackExtension;
        }
        return cleaned.length() > 255 ? cleaned.substring(0, 255) : cleaned;
    }

    private record ValidatedImage(
            byte[] bytes,
            String contentType,
            String extension,
            String sanitizedFilename
    ) {
    }
}
