package lk.lendivo.relocation.web;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lk.lendivo.identity.security.AuthenticatedUserPrincipal;
import lk.lendivo.relocation.service.RelocationImageService;
import lk.lendivo.relocation.service.RelocationWorkflowService;
import lk.lendivo.relocation.web.dto.ConvertToInventoryRequest;
import lk.lendivo.relocation.web.dto.CreateRelocationOfferRequest;
import lk.lendivo.relocation.web.dto.CreateRelocationSubmissionRequest;
import lk.lendivo.relocation.web.dto.InventoryConversionResponse;
import lk.lendivo.relocation.web.dto.ParticipatingShopResponse;
import lk.lendivo.relocation.web.dto.ProvideMoreInfoRequest;
import lk.lendivo.relocation.web.dto.RelocationSubmissionDetailResponse;
import lk.lendivo.relocation.web.dto.RelocationSubmissionImageResponse;
import lk.lendivo.relocation.web.dto.RelocationSubmissionSummaryResponse;
import lk.lendivo.relocation.web.dto.RequestMoreInfoRequest;
import lk.lendivo.relocation.web.dto.RespondToOfferRequest;
import lk.lendivo.relocation.web.dto.ShopDecisionRequest;
import lk.lendivo.relocation.web.dto.UpdateRelocationSubmissionRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/relocation")
public class RelocationController {

    private final RelocationWorkflowService workflowService;
    private final RelocationImageService imageService;

    public RelocationController(
            RelocationWorkflowService workflowService,
            RelocationImageService imageService
    ) {
        this.workflowService = workflowService;
        this.imageService = imageService;
    }

    @GetMapping("/participating-shops")
    @PreAuthorize("hasAnyRole('RELOCATION_SELLER','SHOP_OWNER','ADMIN')")
    public List<ParticipatingShopResponse> listParticipatingShops(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal
    ) {
        return workflowService.listParticipatingShops(principal);
    }

    // ==================== SELLER ENDPOINTS ====================

    @PostMapping("/submissions")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('RELOCATION_SELLER')")
    public RelocationSubmissionDetailResponse createSubmission(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @Valid @RequestBody CreateRelocationSubmissionRequest request
    ) {
        return workflowService.createSubmission(principal, request);
    }

    @GetMapping("/submissions/my")
    @PreAuthorize("hasRole('RELOCATION_SELLER')")
    public List<RelocationSubmissionSummaryResponse> listMySubmissions(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @RequestParam(required = false) String status
    ) {
        return workflowService.listSellerSubmissions(principal, status);
    }

    @GetMapping("/submissions/{submissionId}")
    @PreAuthorize("hasAnyRole('RELOCATION_SELLER','SHOP_OWNER','ADMIN')")
    public RelocationSubmissionDetailResponse getSubmissionDetail(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID submissionId
    ) {
        return workflowService.getSubmissionDetail(principal, submissionId);
    }

    @PutMapping("/submissions/{submissionId}")
    @PreAuthorize("hasRole('RELOCATION_SELLER')")
    public RelocationSubmissionDetailResponse updateSubmission(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID submissionId,
            @Valid @RequestBody UpdateRelocationSubmissionRequest request
    ) {
        return workflowService.updateSubmission(principal, submissionId, request);
    }

    @PostMapping(
            value = "/submissions/{submissionId}/images",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('RELOCATION_SELLER')")
    public List<RelocationSubmissionImageResponse> uploadImages(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID submissionId,
            @RequestParam("files") List<MultipartFile> files
    ) {
        return imageService.uploadImages(principal, submissionId, files);
    }

    @GetMapping("/submissions/{submissionId}/images")
    @PreAuthorize("hasAnyRole('RELOCATION_SELLER','SHOP_OWNER','ADMIN')")
    public List<RelocationSubmissionImageResponse> listImages(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID submissionId
    ) {
        return imageService.listAuthorizedImages(principal, submissionId);
    }

    @DeleteMapping("/submissions/{submissionId}/images/{imageId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAnyRole('RELOCATION_SELLER','ADMIN')")
    public void deleteImage(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID submissionId,
            @PathVariable UUID imageId
    ) {
        imageService.deleteImage(principal, submissionId, imageId);
    }

    @PostMapping("/submissions/{submissionId}/respond-info")
    @PreAuthorize("hasRole('RELOCATION_SELLER')")
    public RelocationSubmissionDetailResponse provideMoreInformation(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID submissionId,
            @Valid @RequestBody ProvideMoreInfoRequest request
    ) {
        return workflowService.provideMoreInformation(principal, submissionId, request);
    }

    @PostMapping("/submissions/{submissionId}/offers/{offerId}/accept")
    @PreAuthorize("hasRole('RELOCATION_SELLER')")
    public RelocationSubmissionDetailResponse acceptOffer(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID submissionId,
            @PathVariable UUID offerId,
            @Valid @RequestBody(required = false) RespondToOfferRequest request
    ) {
        return workflowService.acceptOffer(principal, submissionId, offerId, request);
    }

    @PostMapping("/submissions/{submissionId}/offers/{offerId}/decline")
    @PreAuthorize("hasRole('RELOCATION_SELLER')")
    public RelocationSubmissionDetailResponse declineOffer(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID submissionId,
            @PathVariable UUID offerId,
            @Valid @RequestBody(required = false) RespondToOfferRequest request
    ) {
        return workflowService.declineOffer(principal, submissionId, offerId, request);
    }

    @PostMapping("/submissions/{submissionId}/withdraw")
    @PreAuthorize("hasRole('RELOCATION_SELLER')")
    public RelocationSubmissionDetailResponse withdrawSubmission(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID submissionId,
            @Valid @RequestBody(required = false) ShopDecisionRequest request
    ) {
        return workflowService.withdrawSubmission(principal, submissionId, request);
    }

    // ==================== SHOP REVIEW & CONVERSION ENDPOINTS ====================

    @GetMapping("/shop/submissions")
    @PreAuthorize("hasAnyRole('SHOP_OWNER','ADMIN')")
    public List<RelocationSubmissionSummaryResponse> listShopSubmissions(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @RequestParam(required = false) UUID shopId,
            @RequestParam(required = false) String status
    ) {
        return workflowService.listShopSubmissions(principal, shopId, status);
    }

    @PostMapping("/submissions/{submissionId}/start-review")
    @PreAuthorize("hasAnyRole('SHOP_OWNER','ADMIN')")
    public RelocationSubmissionDetailResponse startReview(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID submissionId,
            @Valid @RequestBody(required = false) ShopDecisionRequest request
    ) {
        return workflowService.startReview(principal, submissionId, request);
    }

    @PostMapping("/submissions/{submissionId}/request-info")
    @PreAuthorize("hasAnyRole('SHOP_OWNER','ADMIN')")
    public RelocationSubmissionDetailResponse requestMoreInformation(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID submissionId,
            @Valid @RequestBody RequestMoreInfoRequest request
    ) {
        return workflowService.requestMoreInformation(principal, submissionId, request);
    }

    @PostMapping("/submissions/{submissionId}/offers")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('SHOP_OWNER','ADMIN')")
    public RelocationSubmissionDetailResponse createOffer(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID submissionId,
            @Valid @RequestBody CreateRelocationOfferRequest request
    ) {
        return workflowService.createOffer(principal, submissionId, request);
    }

    @PostMapping("/submissions/{submissionId}/shop-accept")
    @PreAuthorize("hasAnyRole('SHOP_OWNER','ADMIN')")
    public RelocationSubmissionDetailResponse shopAcceptSubmission(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID submissionId,
            @Valid @RequestBody(required = false) ShopDecisionRequest request
    ) {
        return workflowService.shopAcceptSubmission(principal, submissionId, request);
    }

    @PostMapping("/submissions/{submissionId}/reject")
    @PreAuthorize("hasAnyRole('SHOP_OWNER','ADMIN')")
    public RelocationSubmissionDetailResponse rejectSubmission(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID submissionId,
            @Valid @RequestBody ShopDecisionRequest request
    ) {
        return workflowService.rejectSubmission(principal, submissionId, request);
    }

    @PostMapping("/submissions/{submissionId}/convert-to-inventory")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('SHOP_OWNER')")
    public InventoryConversionResponse convertToInventory(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID submissionId,
            @Valid @RequestBody ConvertToInventoryRequest request
    ) {
        return workflowService.convertToInventory(principal, submissionId, request);
    }
}
