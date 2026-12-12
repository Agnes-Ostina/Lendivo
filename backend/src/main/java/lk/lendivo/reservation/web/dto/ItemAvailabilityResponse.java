package lk.lendivo.reservation.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import lk.lendivo.catalogue.domain.RentalRateUnit;

public record ItemAvailabilityResponse(
        UUID itemId,
        LocalDate startDate,
        LocalDate endDate,
        int rentalDays,
        int totalQuantity,
        int reservedQuantity,
        int availableQuantity,
        int requestedQuantity,
        boolean available,
        BigDecimal unitRentalRate,
        RentalRateUnit rentalRateUnit,
        BigDecimal depositPerUnit,
        BigDecimal estimatedRentalAmount,
        BigDecimal estimatedDepositAmount,
        BigDecimal estimatedTotalAmount
) {
}
