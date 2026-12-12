package lk.lendivo.reservation.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import lk.lendivo.catalogue.domain.RentalItem;
import lk.lendivo.catalogue.repository.RentalItemRepository;
import lk.lendivo.marketplace.exception.MarketplaceItemNotFoundException;
import lk.lendivo.reservation.domain.ReservationStatus;
import lk.lendivo.reservation.exception.ReservationValidationException;
import lk.lendivo.reservation.repository.ReservationItemRepository;
import lk.lendivo.reservation.web.dto.ItemAvailabilityResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AvailabilityService {

    private final RentalItemRepository rentalItemRepository;
    private final ReservationItemRepository reservationItemRepository;

    public AvailabilityService(
            RentalItemRepository rentalItemRepository,
            ReservationItemRepository reservationItemRepository
    ) {
        this.rentalItemRepository = rentalItemRepository;
        this.reservationItemRepository = reservationItemRepository;
    }

    @Transactional(readOnly = true)
    public ItemAvailabilityResponse checkAvailability(
            UUID rentalItemId,
            LocalDate startDate,
            LocalDate endDate,
            Integer rawQuantity
    ) {
        int requestedQuantity = rawQuantity == null ? 1 : rawQuantity;
        if (requestedQuantity < 1) {
            throw new ReservationValidationException(
                    "Invalid requested quantity.",
                    Map.of("quantity", "Quantity must be at least 1.")
            );
        }

        int rentalDays = ReservationPricingHelper.validateAndCalculateRentalDays(startDate, endDate);

        RentalItem item = rentalItemRepository.findWithDetailsById(rentalItemId)
                .filter(ReservationPricingHelper::isReservableListing)
                .orElseThrow(MarketplaceItemNotFoundException::new);

        int totalQuantity = item.getTotalQuantity();
        int reservedQuantity = reservationItemRepository.sumReservedQuantityOverlapping(
                item.getId(),
                startDate,
                endDate,
                ReservationStatus.INVENTORY_CONSUMING_STATUSES
        );
        int availableQuantity = Math.max(0, totalQuantity - reservedQuantity);
        boolean available = availableQuantity >= requestedQuantity;

        BigDecimal estimatedRental = ReservationPricingHelper.calculateLineRentalTotal(
                item.getRentalRate(),
                item.getRentalRateUnit(),
                rentalDays,
                requestedQuantity
        );
        BigDecimal estimatedDeposit = ReservationPricingHelper.calculateLineDepositTotal(
                item.getRefundableDeposit(),
                requestedQuantity
        );
        BigDecimal estimatedTotal = estimatedRental.add(estimatedDeposit);

        return new ItemAvailabilityResponse(
                item.getId(),
                startDate,
                endDate,
                rentalDays,
                totalQuantity,
                reservedQuantity,
                availableQuantity,
                requestedQuantity,
                available,
                item.getRentalRate(),
                item.getRentalRateUnit(),
                item.getRefundableDeposit(),
                estimatedRental,
                estimatedDeposit,
                estimatedTotal
        );
    }
}
