package lk.lendivo.inspection.web;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lk.lendivo.identity.security.AuthenticatedUserPrincipal;
import lk.lendivo.inspection.domain.InspectionType;
import lk.lendivo.inspection.service.ConditionInspectionService;
import lk.lendivo.inspection.web.dto.AcknowledgeInspectionRequest;
import lk.lendivo.inspection.web.dto.ConditionInspectionResponse;
import lk.lendivo.inspection.web.dto.CreateInspectionRequest;
import lk.lendivo.inspection.web.dto.InspectionEvidenceResponse;
import lk.lendivo.inspection.web.dto.UpdateInspectionRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/reservations/{reservationId}/inspections")
public class ConditionInspectionController {

    private final ConditionInspectionService inspectionService;

    public ConditionInspectionController(ConditionInspectionService inspectionService) {
        this.inspectionService = inspectionService;
    }

    @GetMapping
    public ResponseEntity<List<ConditionInspectionResponse>> listAllInspections(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID reservationId
    ) {
        return ResponseEntity.ok(inspectionService.listInspections(principal, reservationId, null, null));
    }

    @PostMapping("/pickup")
    public ResponseEntity<ConditionInspectionResponse> createPickupInspection(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID reservationId,
            @Valid @RequestBody CreateInspectionRequest request
    ) {
        ConditionInspectionResponse created = inspectionService.createInspection(
                principal, reservationId, InspectionType.PICKUP, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/pickup")
    public ResponseEntity<List<ConditionInspectionResponse>> getPickupInspections(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID reservationId,
            @RequestParam(name = "rentalItemId", required = false) UUID rentalItemId
    ) {
        return ResponseEntity.ok(
                inspectionService.listInspections(principal, reservationId, InspectionType.PICKUP, rentalItemId));
    }

    @PostMapping("/return")
    public ResponseEntity<ConditionInspectionResponse> createReturnInspection(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID reservationId,
            @Valid @RequestBody CreateInspectionRequest request
    ) {
        ConditionInspectionResponse created = inspectionService.createInspection(
                principal, reservationId, InspectionType.RETURN, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/return")
    public ResponseEntity<List<ConditionInspectionResponse>> getReturnInspections(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID reservationId,
            @RequestParam(name = "rentalItemId", required = false) UUID rentalItemId
    ) {
        return ResponseEntity.ok(
                inspectionService.listInspections(principal, reservationId, InspectionType.RETURN, rentalItemId));
    }

    @GetMapping("/{inspectionId}")
    public ResponseEntity<ConditionInspectionResponse> getInspection(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID reservationId,
            @PathVariable UUID inspectionId
    ) {
        return ResponseEntity.ok(inspectionService.getInspection(principal, reservationId, inspectionId));
    }

    @PutMapping("/{inspectionId}")
    public ResponseEntity<ConditionInspectionResponse> updateInspection(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID reservationId,
            @PathVariable UUID inspectionId,
            @Valid @RequestBody UpdateInspectionRequest request
    ) {
        return ResponseEntity.ok(
                inspectionService.updateInspection(principal, reservationId, inspectionId, request));
    }

    @PostMapping(value = "/{inspectionId}/evidence", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<List<InspectionEvidenceResponse>> uploadEvidence(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID reservationId,
            @PathVariable UUID inspectionId,
            @RequestPart("files") List<MultipartFile> files,
            @RequestParam(name = "caption", required = false) String caption
    ) {
        List<InspectionEvidenceResponse> uploaded = inspectionService.uploadEvidence(
                principal, reservationId, inspectionId, files, caption);
        return ResponseEntity.status(HttpStatus.CREATED).body(uploaded);
    }

    @GetMapping("/{inspectionId}/evidence")
    public ResponseEntity<List<InspectionEvidenceResponse>> listEvidence(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID reservationId,
            @PathVariable UUID inspectionId
    ) {
        return ResponseEntity.ok(inspectionService.listEvidence(principal, reservationId, inspectionId));
    }

    @PostMapping("/{inspectionId}/complete")
    public ResponseEntity<ConditionInspectionResponse> completeInspection(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID reservationId,
            @PathVariable UUID inspectionId
    ) {
        return ResponseEntity.ok(
                inspectionService.completeInspection(principal, reservationId, inspectionId));
    }

    @PostMapping("/{inspectionId}/acknowledge/customer")
    public ResponseEntity<ConditionInspectionResponse> acknowledgeAsCustomer(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID reservationId,
            @PathVariable UUID inspectionId,
            @Valid @RequestBody(required = false) AcknowledgeInspectionRequest request
    ) {
        return ResponseEntity.ok(
                inspectionService.acknowledgeAsCustomer(principal, reservationId, inspectionId, request));
    }

    @PostMapping("/{inspectionId}/acknowledge/provider")
    public ResponseEntity<ConditionInspectionResponse> acknowledgeAsProvider(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID reservationId,
            @PathVariable UUID inspectionId,
            @Valid @RequestBody(required = false) AcknowledgeInspectionRequest request
    ) {
        return ResponseEntity.ok(
                inspectionService.acknowledgeAsProvider(principal, reservationId, inspectionId, request));
    }
}
