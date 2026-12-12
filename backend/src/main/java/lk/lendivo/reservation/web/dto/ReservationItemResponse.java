package lk.lendivo.reservation.web.dto;

import java.math.BigDecimal;
import java.util.UUID;
import lk.lendivo.catalogue.domain.RentalRateUnit;
import lk.lendivo.reservation.domain.ReservationItem;

public record ReservationItemResponse(
        UUID id,
        UUID rentalItemId,
        String itemName,
        int quantity,
        BigDecimal unitRentalRate,
        RentalRateUnit rentalRateUnit,
        BigDecimal depositPerUnit,
        BigDecimal lineRentalTotal,
        BigDecimal lineDepositTotal
) {
    public static ReservationItemResponse from(ReservationItem item) {
        return new ReservationItemResponse(
                item.getId(),
                item.getRentalItem().getId(),
                item.getItemNameSnapshot(),
                item.getQuantity(),
                item.getUnitRentalRate(),
                item.getRentalRateUnit(),
                item.getDepositPerUnit(),
                item.getLineRentalTotal(),
                item.getLineDepositTotal()
        );
    }
}
