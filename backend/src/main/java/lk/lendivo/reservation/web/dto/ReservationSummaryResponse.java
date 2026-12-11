package lk.lendivo.reservation.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lk.lendivo.catalogue.domain.RentalItemOwnerType;
import lk.lendivo.reservation.domain.Reservation;
import lk.lendivo.reservation.domain.ReservationStatus;

public record ReservationSummaryResponse(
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
        RentalItemOwnerType providerType,
        String providerDisplayName,
        String customerName,
        List<ReservationItemResponse> items,
        Instant createdAt,
        Instant updatedAt
) {
    public static ReservationSummaryResponse from(
            Reservation reservation,
            List<ReservationItemResponse> items
    ) {
        String providerName = reservation.getShop() != null
                ? reservation.getShop().getName()
                : reservation.getProviderProfile().getDisplayName();
        return new ReservationSummaryResponse(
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
                reservation.getProviderType(),
                providerName,
                reservation.getCustomer().getFullName(),
                items,
                reservation.getCreatedAt(),
                reservation.getUpdatedAt()
        );
    }
}
