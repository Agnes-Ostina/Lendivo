package lk.lendivo.reservation.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import lk.lendivo.catalogue.domain.RentalRateUnit;
import lk.lendivo.pricing.domain.LateFeeUnit;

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
        BigDecimal estimatedTotalAmount,
        BigDecimal advanceAmountDue,
        BigDecimal remainingPickupAmount,
        String additionalChargeDescription,
        BigDecimal additionalChargesTotal,
        BigDecimal lateFeeAmount,
        LateFeeUnit lateFeeUnit
) {
}
