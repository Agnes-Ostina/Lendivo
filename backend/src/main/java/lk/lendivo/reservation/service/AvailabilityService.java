package lk.lendivo.reservation.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lk.lendivo.catalogue.domain.RentalItem;
import lk.lendivo.catalogue.domain.RentalItemOwnerType;
import lk.lendivo.catalogue.repository.RentalItemRepository;
import lk.lendivo.marketplace.exception.MarketplaceItemNotFoundException;
import lk.lendivo.pricing.domain.AdvancePaymentType;
import lk.lendivo.pricing.domain.LateFeeUnit;
import lk.lendivo.pricing.domain.ProviderPricingRule;
import lk.lendivo.pricing.service.ProviderPricingRuleService;
import lk.lendivo.pricing.service.RentalPricingCalculator;
import lk.lendivo.provider.domain.ProviderProfile;
import lk.lendivo.reservation.domain.ReservationStatus;
import lk.lendivo.reservation.exception.ReservationValidationException;
import lk.lendivo.reservation.repository.ReservationItemRepository;
import lk.lendivo.reservation.web.dto.ItemAvailabilityResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AvailabilityService {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    private final RentalItemRepository rentalItemRepository;
    private final ReservationItemRepository reservationItemRepository;
    private final ProviderPricingRuleService pricingRuleService;
    private final RentalPricingCalculator pricingCalculator;

    public AvailabilityService(
            RentalItemRepository rentalItemRepository,
            ReservationItemRepository reservationItemRepository,
            ProviderPricingRuleService pricingRuleService,
            RentalPricingCalculator pricingCalculator
    ) {
        this.rentalItemRepository = rentalItemRepository;
        this.reservationItemRepository = reservationItemRepository;
        this.pricingRuleService = pricingRuleService;
        this.pricingCalculator = pricingCalculator;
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

        ProviderProfile providerProfile = item.getOwnerType() == RentalItemOwnerType.SHOP
                ? item.getShop().getProviderProfile()
                : item.getProviderProfile();
        Optional<ProviderPricingRule> activeRule = pricingRuleService.findApplicableRule(
                providerProfile,
                item.getShop(),
                startDate
        );

        int minDuration = activeRule.map(ProviderPricingRule::getMinRentalDuration).orElse(1);
        int billableUnits = pricingCalculator.calculateBillableUnitsFromDays(
                rentalDays,
                item.getRentalRateUnit(),
                minDuration
        );

        AdvancePaymentType advanceType = activeRule
                .map(ProviderPricingRule::getAdvancePaymentType)
                .orElse(AdvancePaymentType.PERCENTAGE);
        BigDecimal advanceValue = activeRule
                .map(ProviderPricingRule::getAdvancePaymentValue)
                .orElse(ZERO);
        String additionalDesc = activeRule
                .map(ProviderPricingRule::getAdditionalChargeDescription)
                .orElse(null);
        BigDecimal additionalAmount = activeRule
                .map(ProviderPricingRule::getAdditionalChargeAmount)
                .orElse(ZERO);
        BigDecimal lateFeeAmount = activeRule
                .map(ProviderPricingRule::getLateFeeAmount)
                .orElse(ZERO);
        LateFeeUnit lateFeeUnit = activeRule
                .map(ProviderPricingRule::getLateFeeUnit)
                .orElse(LateFeeUnit.DAILY);

        RentalPricingCalculator.ChargeCalculationResult charges = pricingCalculator.calculateCharges(
                item.getRentalRate(),
                item.getRentalRateUnit(),
                billableUnits,
                requestedQuantity,
                item.getRefundableDeposit(),
                advanceType,
                advanceValue,
                additionalAmount
        );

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
                charges.rentalSubtotal(),
                charges.refundableDeposit(),
                charges.totalEstimatedAmount(),
                charges.advanceAmountDue(),
                charges.remainingPickupAmount(),
                additionalDesc,
                charges.additionalChargesTotal(),
                lateFeeAmount,
                lateFeeUnit
        );
    }
}
