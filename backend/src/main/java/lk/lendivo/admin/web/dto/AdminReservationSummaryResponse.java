package lk.lendivo.admin.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lk.lendivo.catalogue.domain.RentalItemOwnerType;
import lk.lendivo.reservation.domain.Reservation;
import lk.lendivo.reservation.domain.ReservationStatus;

public record AdminReservationSummaryResponse(
        UUID id,
        String reservationReference,
        ReservationStatus status,
        UUID customerId,
        String customerName,
        String customerEmail,
        UUID providerUserId,
        String providerDisplayName,
        RentalItemOwnerType providerType,
        String shopName,
        LocalDate startDate,
        LocalDate endDate,
        int rentalDays,
        BigDecimal totalRentalAmount,
        BigDecimal totalDepositAmount,
        Instant createdAt,
        Instant updatedAt
) {
    public static AdminReservationSummaryResponse from(Reservation r) {
        return new AdminReservationSummaryResponse(
                r.getId(),
                r.getReservationReference(),
                r.getStatus(),
                r.getCustomer().getId(),
                r.getCustomer().getFullName(),
                r.getCustomer().getEmail(),
                r.getProviderUser().getId(),
                r.getProviderProfile().getDisplayName(),
                r.getProviderType(),
                r.getShop() != null ? r.getShop().getName() : null,
                r.getStartDate(),
                r.getEndDate(),
                r.getRentalDays(),
                r.getTotalRentalAmount(),
                r.getTotalDepositAmount(),
                r.getCreatedAt(),
                r.getUpdatedAt()
        );
    }
}
