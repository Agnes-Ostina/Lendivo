package lk.lendivo.catalogue.web;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lk.lendivo.catalogue.service.RentalItemImageService;
import lk.lendivo.catalogue.service.RentalItemService;
import lk.lendivo.catalogue.web.dto.CreateRentalItemRequest;
import lk.lendivo.catalogue.web.dto.ItemConditionRequest;
import lk.lendivo.catalogue.web.dto.ItemConditionResponse;
import lk.lendivo.catalogue.web.dto.RentalItemImageResponse;
import lk.lendivo.catalogue.web.dto.RentalItemResponse;
import lk.lendivo.catalogue.web.dto.UpdateRentalItemRequest;
import lk.lendivo.identity.security.AuthenticatedUserPrincipal;
import lk.lendivo.identity.security.RoleAuthorization;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/catalogue/items")
public class RentalItemController {

    private final RentalItemService rentalItemService;
    private final RentalItemImageService rentalItemImageService;

    public RentalItemController(
            RentalItemService rentalItemService,
            RentalItemImageService rentalItemImageService
    ) {
        this.rentalItemService = rentalItemService;
        this.rentalItemImageService = rentalItemImageService;
    }

    @PostMapping
    @PreAuthorize(RoleAuthorization.HAS_ANY_PROVIDER)
    public ResponseEntity<RentalItemResponse> createItem(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @Valid @RequestBody CreateRentalItemRequest request
    ) {
        RentalItemResponse created = rentalItemService.createItem(principal, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping
    @PreAuthorize(RoleAuthorization.HAS_ANY_PROVIDER_OR_ADMIN)
    public ResponseEntity<List<RentalItemResponse>> listItems(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal
    ) {
        return ResponseEntity.ok(rentalItemService.listItems(principal));
    }

    @GetMapping("/{itemId}")
    @PreAuthorize(RoleAuthorization.HAS_ANY_PROVIDER_OR_ADMIN)
    public ResponseEntity<RentalItemResponse> getItem(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID itemId
    ) {
        return ResponseEntity.ok(rentalItemService.getItem(principal, itemId));
    }

    @PutMapping("/{itemId}")
    @PreAuthorize(RoleAuthorization.HAS_ANY_PROVIDER)
    public ResponseEntity<RentalItemResponse> updateItem(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID itemId,
            @Valid @RequestBody UpdateRentalItemRequest request
    ) {
        return ResponseEntity.ok(rentalItemService.updateItem(principal, itemId, request));
    }

    @PutMapping("/{itemId}/condition")
    @PreAuthorize(RoleAuthorization.HAS_ANY_PROVIDER)
    public ResponseEntity<ItemConditionResponse> updateCondition(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID itemId,
            @Valid @RequestBody ItemConditionRequest request
    ) {
        return ResponseEntity.ok(rentalItemService.updateCondition(principal, itemId, request));
    }

    @PatchMapping("/{itemId}/publish")
    @PreAuthorize(RoleAuthorization.HAS_ANY_PROVIDER)
    public ResponseEntity<RentalItemResponse> publishItem(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID itemId
    ) {
        return ResponseEntity.ok(rentalItemService.publishItem(principal, itemId));
    }

    @PatchMapping("/{itemId}/unpublish")
    @PreAuthorize(RoleAuthorization.HAS_ANY_PROVIDER_OR_ADMIN)
    public ResponseEntity<RentalItemResponse> unpublishItem(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID itemId
    ) {
        return ResponseEntity.ok(rentalItemService.unpublishItem(principal, itemId));
    }

    @PostMapping(value = "/{itemId}/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(RoleAuthorization.HAS_ANY_PROVIDER)
    public ResponseEntity<List<RentalItemImageResponse>> uploadImages(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID itemId,
            @RequestPart("files") List<MultipartFile> files
    ) {
        List<RentalItemImageResponse> uploaded = rentalItemImageService.uploadImages(principal, itemId, files);
        return ResponseEntity.status(HttpStatus.CREATED).body(uploaded);
    }

    @GetMapping("/{itemId}/images")
    @PreAuthorize(RoleAuthorization.HAS_ANY_PROVIDER_OR_ADMIN)
    public ResponseEntity<List<RentalItemImageResponse>> listImages(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID itemId
    ) {
        return ResponseEntity.ok(rentalItemImageService.listImages(principal, itemId));
    }

    @DeleteMapping("/{itemId}/images/{imageId}")
    @PreAuthorize(RoleAuthorization.HAS_ANY_PROVIDER)
    public ResponseEntity<Void> deleteImage(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID itemId,
            @PathVariable UUID imageId
    ) {
        rentalItemImageService.deleteImage(principal, itemId, imageId);
        return ResponseEntity.noContent().build();
    }
}
