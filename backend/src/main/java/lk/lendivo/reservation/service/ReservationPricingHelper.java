package lk.lendivo.reservation.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import lk.lendivo.catalogue.domain.ListingStatus;
import lk.lendivo.catalogue.domain.RentalItem;
import lk.lendivo.catalogue.domain.RentalItemOwnerType;
import lk.lendivo.catalogue.domain.RentalRateUnit;
import lk.lendivo.provider.domain.ProviderProfile;
import lk.lendivo.reservation.exception.ReservationValidationException;
import lk.lendivo.shop.domain.Shop;

final class ReservationPricingHelper {

    static final int MAX_RENTAL_DAYS = 365;

    private ReservationPricingHelper() {
    }

    static int validateAndCalculateRentalDays(LocalDate startDate, LocalDate endDate) {
        Map<String, String> errors = new LinkedHashMap<>();
        LocalDate today = LocalDate.now();

        if (startDate == null) {
            errors.put("startDate", "Start date is required.");
        } else if (startDate.isBefore(today)) {
            errors.put("startDate", "Start date cannot be in the past.");
        }

        if (endDate == null) {
            errors.put("endDate", "End date is required.");
        }

        if (startDate != null && endDate != null) {
            if (!endDate.isAfter(startDate)) {
                errors.put("endDate", "End date must be after start date.");
            } else {
                long days = ChronoUnit.DAYS.between(startDate, endDate);
                if (days > MAX_RENTAL_DAYS) {
                    errors.put("endDate", "Rental duration cannot exceed " + MAX_RENTAL_DAYS + " days.");
                }
            }
        }

        if (!errors.isEmpty()) {
            throw new ReservationValidationException("Invalid reservation date range.", errors);
        }

        return (int) ChronoUnit.DAYS.between(startDate, endDate);
    }

    static BigDecimal calculateLineRentalTotal(
            BigDecimal unitRate,
            RentalRateUnit unit,
            int rentalDays,
            int quantity
    ) {
        int billableUnits = switch (unit) {
            case DAILY -> rentalDays;
            case WEEKLY -> (rentalDays + 6) / 7;
            case HOURLY -> rentalDays * 24;
        };
        return unitRate
                .multiply(BigDecimal.valueOf(billableUnits))
                .multiply(BigDecimal.valueOf(quantity))
                .setScale(2, RoundingMode.HALF_UP);
    }

    static BigDecimal calculateLineDepositTotal(BigDecimal depositPerUnit, int quantity) {
        return depositPerUnit
                .multiply(BigDecimal.valueOf(quantity))
                .setScale(2, RoundingMode.HALF_UP);
    }

    static boolean isReservableListing(RentalItem item) {
        if (item == null || item.getListingStatus() != ListingStatus.PUBLISHED) {
            return false;
        }
        if (item.getCategory() == null || !item.getCategory().isActive()) {
            return false;
        }
        if (item.getTotalQuantity() < 1) {
            return false;
        }
        if (item.getOwnerType() == RentalItemOwnerType.SHOP) {
            Shop shop = item.getShop();
            if (shop == null || !shop.isActive()) {
                return false;
            }
            if (item.getShopLocation() != null && !item.getShopLocation().isActive()) {
                return false;
            }
            ProviderProfile profile = shop.getProviderProfile();
            return profile != null
                    && profile.isEligibleToPublishListings()
                    && profile.getUser() != null
                    && profile.getUser().isActive();
        }
        if (item.getOwnerType() == RentalItemOwnerType.INDIVIDUAL_LENDER) {
            ProviderProfile profile = item.getProviderProfile();
            return profile != null
                    && profile.isEligibleToPublishListings()
                    && profile.getUser() != null
                    && profile.getUser().isActive();
        }
        return false;
    }
}
