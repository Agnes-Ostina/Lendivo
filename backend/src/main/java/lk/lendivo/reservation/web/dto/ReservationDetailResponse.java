package lk.lendivo.reservation.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lk.lendivo.catalogue.domain.RentalItemOwnerType;
import lk.lendivo.reservation.domain.Reservation;
import lk.lendivo.reservation.domain.ReservationStatus;

public record ReservationDetailResponse(
        UUID id,
        String reservationReference,
        ReservationStatus status,
        ReservationStatus nextOperationalStatus,
        boolean cancellable,
        LocalDate startDate,
        LocalDate endDate,
        int rentalDays,
        BigDecimal totalRentalAmount,
        BigDecimal totalDepositAmount,
        BigDecimal grandTotalAmount,
        String notes,
        RentalItemOwnerType providerType,
        String providerDisplayName,
        String customerName,
        String customerPhone,
        Instant cancelledAt,
        String cancellationReason,
        List<ReservationItemResponse> items,
        List<ReservationStatusHistoryResponse> statusHistory,
        Instant createdAt,
        Instant updatedAt
) {
    public static ReservationDetailResponse from(
            Reservation reservation,
            List<ReservationItemResponse> items,
            List<ReservationStatusHistoryResponse> statusHistory
    ) {
        String providerName = reservation.getShop() != null
                ? reservation.getShop().getName()
                : reservation.getProviderProfile().getDisplayName();
        return new ReservationDetailResponse(
                reservation.getId(),
                reservation.getReservationReference(),
                reservation.getStatus(),
                reservation.getStatus().nextOperationalStatus(),
                reservation.getStatus().isCancellable(),
                reservation.getStartDate(),
                reservation.getEndDate(),
                reservation.getRentalDays(),
                reservation.getTotalRentalAmount(),
                reservation.getTotalDepositAmount(),
                reservation.getTotalRentalAmount().add(reservation.getTotalDepositAmount()),
                reservation.getNotes(),
                reservation.getProviderType(),
                providerName,
                reservation.getCustomer().getFullName(),
                reservation.getCustomer().getPhoneNumber(),
                reservation.getCancelledAt(),
                reservation.getCancellationReason(),
                items,
                statusHistory,
                reservation.getCreatedAt(),
                reservation.getUpdatedAt()
        );
    }
}
