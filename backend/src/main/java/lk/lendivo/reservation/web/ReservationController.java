package lk.lendivo.reservation.web;

import jakarta.validation.Valid;
import java.util.UUID;
import lk.lendivo.identity.security.AuthenticatedUserPrincipal;
import lk.lendivo.identity.security.RoleAuthorization;
import lk.lendivo.reservation.service.ReservationService;
import lk.lendivo.reservation.web.dto.CancelReservationRequest;
import lk.lendivo.reservation.web.dto.CreateReservationRequest;
import lk.lendivo.reservation.web.dto.ReservationDetailResponse;
import lk.lendivo.reservation.web.dto.ReservationPageResponse;
import lk.lendivo.reservation.web.dto.ReservationSummaryResponse;
import lk.lendivo.reservation.web.dto.TransitionReservationStatusRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ReservationController {

    private final ReservationService reservationService;

    public ReservationController(ReservationService reservationService) {
        this.reservationService = reservationService;
    }

    @PostMapping("/api/reservations")
    @PreAuthorize(RoleAuthorization.HAS_CUSTOMER)
    public ResponseEntity<ReservationDetailResponse> createReservation(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @Valid @RequestBody CreateReservationRequest request
    ) {
        ReservationDetailResponse created = reservationService.createReservation(principal, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/api/reservations/my")
    @PreAuthorize(RoleAuthorization.HAS_CUSTOMER)
    public ResponseEntity<ReservationPageResponse<ReservationSummaryResponse>> listMyReservations(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "page", required = false) Integer page,
            @RequestParam(name = "size", required = false) Integer size
    ) {
        return ResponseEntity.ok(reservationService.listCustomerReservations(principal, status, page, size));
    }

    @GetMapping("/api/provider/reservations")
    @PreAuthorize(RoleAuthorization.HAS_ANY_PROVIDER_OR_ADMIN)
    public ResponseEntity<ReservationPageResponse<ReservationSummaryResponse>> listProviderReservations(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @RequestParam(name = "status", required = false) String status,
            @RequestParam(name = "page", required = false) Integer page,
            @RequestParam(name = "size", required = false) Integer size
    ) {
        return ResponseEntity.ok(reservationService.listProviderReservations(principal, status, page, size));
    }

    @GetMapping("/api/reservations/{reservationId}")
    public ResponseEntity<ReservationDetailResponse> getReservation(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID reservationId
    ) {
        return ResponseEntity.ok(reservationService.getReservationDetail(principal, reservationId));
    }

    @PostMapping("/api/reservations/{reservationId}/cancel")
    public ResponseEntity<ReservationDetailResponse> cancelReservation(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID reservationId,
            @Valid @RequestBody(required = false) CancelReservationRequest request
    ) {
        return ResponseEntity.ok(reservationService.cancelReservation(principal, reservationId, request));
    }

    @PatchMapping("/api/reservations/{reservationId}/status")
    @PreAuthorize(RoleAuthorization.HAS_ANY_PROVIDER_OR_ADMIN)
    public ResponseEntity<ReservationDetailResponse> transitionStatus(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID reservationId,
            @Valid @RequestBody TransitionReservationStatusRequest request
    ) {
        return ResponseEntity.ok(reservationService.transitionStatus(principal, reservationId, request));
    }
}
