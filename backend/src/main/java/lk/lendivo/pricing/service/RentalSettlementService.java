package lk.lendivo.pricing.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lk.lendivo.catalogue.domain.RentalItem;
import lk.lendivo.catalogue.domain.RentalRateUnit;
import lk.lendivo.identity.domain.RoleCode;
import lk.lendivo.identity.domain.User;
import lk.lendivo.identity.repository.UserRepository;
import lk.lendivo.identity.security.AuthenticatedUserPrincipal;
import lk.lendivo.inspection.domain.ConditionInspection;
import lk.lendivo.inspection.repository.ConditionInspectionRepository;
import lk.lendivo.pricing.domain.AdvancePaymentType;
import lk.lendivo.pricing.domain.LateFeeUnit;
import lk.lendivo.pricing.domain.ProviderPricingRule;
import lk.lendivo.pricing.domain.RentalSettlement;
import lk.lendivo.pricing.domain.ReservationChargeBreakdown;
import lk.lendivo.pricing.domain.SettlementLineItem;
import lk.lendivo.pricing.domain.SettlementLineType;
import lk.lendivo.pricing.exception.PricingAccessDeniedException;
import lk.lendivo.pricing.exception.PricingValidationException;
import lk.lendivo.pricing.exception.SettlementConflictException;
import lk.lendivo.pricing.exception.SettlementNotFoundException;
import lk.lendivo.pricing.repository.RentalSettlementRepository;
import lk.lendivo.pricing.repository.ReservationChargeBreakdownRepository;
import lk.lendivo.pricing.repository.SettlementLineItemRepository;
import lk.lendivo.pricing.web.dto.CalculateSettlementRequest;
import lk.lendivo.pricing.web.dto.RecordDamageDeductionRequest;
import lk.lendivo.pricing.web.dto.RentalSettlementResponse;
import lk.lendivo.pricing.web.dto.ReservationChargeBreakdownResponse;
import lk.lendivo.pricing.web.dto.SettlementLineItemResponse;
import lk.lendivo.reservation.domain.Reservation;
import lk.lendivo.reservation.domain.ReservationItem;
import lk.lendivo.reservation.domain.ReservationStatus;
import lk.lendivo.reservation.exception.ReservationNotFoundException;
import lk.lendivo.reservation.repository.ReservationItemRepository;
import lk.lendivo.reservation.repository.ReservationRepository;
import lk.lendivo.notification.service.WorkflowNotificationPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RentalSettlementService {

    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    private final ReservationRepository reservationRepository;
    private final ReservationItemRepository reservationItemRepository;
    private final ReservationChargeBreakdownRepository breakdownRepository;
    private final RentalSettlementRepository settlementRepository;
    private final SettlementLineItemRepository lineItemRepository;
    private final ConditionInspectionRepository inspectionRepository;
    private final ProviderPricingRuleService pricingRuleService;
    private final RentalPricingCalculator pricingCalculator;
    private final LateFeeCalculator lateFeeCalculator;
    private final SettlementCalculator settlementCalculator;
    private final UserRepository userRepository;
    private final WorkflowNotificationPublisher notificationPublisher;

    public RentalSettlementService(
            ReservationRepository reservationRepository,
            ReservationItemRepository reservationItemRepository,
            ReservationChargeBreakdownRepository breakdownRepository,
            RentalSettlementRepository settlementRepository,
            SettlementLineItemRepository lineItemRepository,
            ConditionInspectionRepository inspectionRepository,
            ProviderPricingRuleService pricingRuleService,
            RentalPricingCalculator pricingCalculator,
            LateFeeCalculator lateFeeCalculator,
            SettlementCalculator settlementCalculator,
            UserRepository userRepository,
            WorkflowNotificationPublisher notificationPublisher
    ) {
        this.reservationRepository = reservationRepository;
        this.reservationItemRepository = reservationItemRepository;
        this.breakdownRepository = breakdownRepository;
        this.settlementRepository = settlementRepository;
        this.lineItemRepository = lineItemRepository;
        this.inspectionRepository = inspectionRepository;
        this.pricingRuleService = pricingRuleService;
        this.pricingCalculator = pricingCalculator;
        this.lateFeeCalculator = lateFeeCalculator;
        this.settlementCalculator = settlementCalculator;
        this.userRepository = userRepository;
        this.notificationPublisher = notificationPublisher;
    }

    /**
     * Persists an immutable charge breakdown snapshot at reservation creation time so future
     * changes to the provider's pricing rules never alter existing reservations.
     */
    @Transactional
    public ReservationChargeBreakdown createChargeBreakdownSnapshot(
            Reservation reservation,
            RentalRateUnit primaryRateUnit
    ) {
        Optional<ProviderPricingRule> applicableRule = pricingRuleService.findApplicableRule(
                reservation.getProviderProfile(),
                reservation.getShop(),
                reservation.getStartDate()
        );

        int minDuration = applicableRule.map(ProviderPricingRule::getMinRentalDuration).orElse(1);
        int billableUnits = pricingCalculator.calculateBillableUnitsFromDays(
                reservation.getRentalDays(),
                primaryRateUnit,
                minDuration
        );

        AdvancePaymentType advanceType = applicableRule
                .map(ProviderPricingRule::getAdvancePaymentType)
                .orElse(AdvancePaymentType.PERCENTAGE);
        BigDecimal advanceValue = applicableRule
                .map(ProviderPricingRule::getAdvancePaymentValue)
                .orElse(ZERO);

        String additionalDesc = applicableRule
                .map(ProviderPricingRule::getAdditionalChargeDescription)
                .orElse(null);
        BigDecimal additionalTotal = applicableRule
                .map(ProviderPricingRule::getAdditionalChargeAmount)
                .orElse(ZERO)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal lateFeeRate = applicableRule
                .map(ProviderPricingRule::getLateFeeAmount)
                .orElse(ZERO)
                .setScale(2, RoundingMode.HALF_UP);
        LateFeeUnit lateFeeUnit = applicableRule
                .map(ProviderPricingRule::getLateFeeUnit)
                .orElse(LateFeeUnit.DAILY);

        BigDecimal rentalSubtotal = reservation.getTotalRentalAmount().setScale(2, RoundingMode.HALF_UP);
        BigDecimal deposit = reservation.getTotalDepositAmount().setScale(2, RoundingMode.HALF_UP);
        BigDecimal advanceDue = pricingCalculator.calculateAdvanceAmount(rentalSubtotal, advanceType, advanceValue);
        BigDecimal remainingPickup = rentalSubtotal.subtract(advanceDue).setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalEstimated = rentalSubtotal.add(additionalTotal).add(deposit).setScale(2, RoundingMode.HALF_UP);

        ReservationChargeBreakdown snapshot = new ReservationChargeBreakdown(
                reservation,
                applicableRule.orElse(null),
                billableUnits,
                primaryRateUnit,
                rentalSubtotal,
                advanceType,
                advanceValue,
                advanceDue,
                remainingPickup,
                deposit,
                additionalDesc,
                additionalTotal,
                lateFeeRate,
                lateFeeUnit,
                totalEstimated
        );

        return breakdownRepository.saveAndFlush(snapshot);
    }

    @Transactional(readOnly = true)
    public ReservationChargeBreakdownResponse getChargeBreakdown(
            AuthenticatedUserPrincipal principal,
            UUID reservationId
    ) {
        requireActiveUser(principal.userId());
        Reservation reservation = loadReservationOrThrow(reservationId);
        assertParticipantOrAdmin(principal, reservation);

        ReservationChargeBreakdown breakdown = breakdownRepository.findByReservationId(reservation.getId())
                .orElseGet(() -> buildFallbackBreakdown(reservation));
        return ReservationChargeBreakdownResponse.from(breakdown);
    }

    @Transactional
    public RentalSettlementResponse calculateOrRecalculateSettlement(
            AuthenticatedUserPrincipal principal,
            UUID reservationId,
            CalculateSettlementRequest request
    ) {
        User actor = requireActiveUser(principal.userId());
        Reservation reservation = loadReservationOrThrow(reservationId);
        assertProviderOrAdmin(principal, reservation);

        Optional<RentalSettlement> existingOpt = settlementRepository.findWithDetailsByReservationId(reservationId);
        if (existingOpt.isPresent() && existingOpt.get().isFinalized()) {
            throw new SettlementConflictException(
                    "Settlement has already been finalized and cannot be recalculated.");
        }

        ReservationChargeBreakdown breakdown = breakdownRepository.findByReservationId(reservationId)
                .orElseGet(() -> buildFallbackBreakdown(reservation));

        Instant agreedReturnAt = reservation.getEndDate().atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant actualReturnAt = request != null && request.actualReturnAt() != null
                ? request.actualReturnAt()
                : (existingOpt.map(RentalSettlement::getActualReturnAt).orElse(agreedReturnAt));

        Instant startAt = reservation.getStartDate().atStartOfDay(ZoneOffset.UTC).toInstant();
        if (actualReturnAt.isBefore(startAt)) {
            throw new PricingValidationException(
                    "Actual return timestamp cannot be earlier than the reservation start date.",
                    Map.of("actualReturnAt", "Actual return time must be on or after the reservation start date.")
            );
        }

        LateFeeCalculator.LateFeeResult lateFeeResult = reservation.getStatus() == ReservationStatus.CANCELLED
                ? new LateFeeCalculator.LateFeeResult(0, breakdown.getLateFeeUnitSnapshot(), ZERO)
                : lateFeeCalculator.calculate(
                        agreedReturnAt,
                        actualReturnAt,
                        breakdown.getLateFeeRateSnapshot(),
                        breakdown.getLateFeeUnitSnapshot()
                );

        RentalSettlement settlement = existingOpt.orElseGet(() -> settlementRepository.saveAndFlush(
                new RentalSettlement(
                        reservation,
                        agreedReturnAt,
                        actualReturnAt,
                        breakdown.getRentalSubtotal(),
                        breakdown.getAdvanceAmountDue(),
                        breakdown.getRemainingPickupAmount(),
                        breakdown.getRefundableDeposit(),
                        breakdown.getAdditionalChargesTotal(),
                        ZERO,
                        ZERO,
                        ZERO,
                        breakdown.getRentalSubtotal(),
                        ZERO,
                        ZERO,
                        ZERO,
                        ZERO,
                        ZERO,
                        actor
                )));

        // Replace auto-generated ADDITIONAL_CHARGE and LATE_FEE lines idempotently (zero duplicates!)
        replaceAutoGeneratedLine(
                settlement,
                SettlementLineType.ADDITIONAL_CHARGE,
                reservation.getStatus() == ReservationStatus.CANCELLED ? ZERO : breakdown.getAdditionalChargesTotal(),
                breakdown.getAdditionalChargeDescription() != null
                        ? breakdown.getAdditionalChargeDescription()
                        : "Configured provider additional charge",
                actor
        );

        String lateFeeDesc = lateFeeResult.lateUnits() > 0
                ? "Late return fee (" + lateFeeResult.lateUnits() + " "
                + lateFeeResult.unit().name().toLowerCase() + " period(s) past agreed return)"
                : null;
        replaceAutoGeneratedLine(
                settlement,
                SettlementLineType.LATE_FEE,
                lateFeeResult.lateFeeAmount(),
                lateFeeDesc,
                actor
        );

        // Sum preserved manually recorded provider-reviewed damage deductions
        BigDecimal damageDeductionsTotal = sumLineItemsByType(settlement.getId(), SettlementLineType.DAMAGE_DEDUCTION);
        BigDecimal additionalChargesTotal = sumLineItemsByType(settlement.getId(), SettlementLineType.ADDITIONAL_CHARGE);
        BigDecimal lateFeesTotal = sumLineItemsByType(settlement.getId(), SettlementLineType.LATE_FEE);

        SettlementCalculator.SettlementCalculationResult calc = settlementCalculator.calculate(
                reservation.getStatus(),
                breakdown.getRentalSubtotal(),
                breakdown.getAdvanceAmountDue(),
                breakdown.getRemainingPickupAmount(),
                breakdown.getRefundableDeposit(),
                additionalChargesTotal,
                lateFeesTotal,
                damageDeductionsTotal
        );

        settlement.applyCalculation(
                actualReturnAt,
                calc.originalRentalAmount(),
                calc.advanceAmount(),
                calc.remainingPickupAmount(),
                calc.refundableDeposit(),
                calc.additionalChargesTotal(),
                calc.lateFeesTotal(),
                calc.damageDeductionsTotal(),
                calc.totalDeductions(),
                calc.totalPayableAmount(),
                calc.amountAlreadyPaid(),
                calc.remainingAmountDue(),
                calc.depositDeductedAmount(),
                calc.finalRefundableAmount(),
                calc.finalAdditionalAmountDue(),
                actor
        );

        boolean finalizedNow = request != null && Boolean.TRUE.equals(request.finalizeSettlement());
        if (finalizedNow) {
            settlement.finalizeSettlement(actor);
        }

        RentalSettlement saved = settlementRepository.saveAndFlush(settlement);
        if (finalizedNow && saved.isFinalized()) {
            notificationPublisher.notifySettlementFinalized(saved);
        }
        return toSettlementResponse(saved);
    }

    @Transactional
    public RentalSettlementResponse recordDamageDeduction(
            AuthenticatedUserPrincipal principal,
            UUID reservationId,
            RecordDamageDeductionRequest request
    ) {
        User actor = requireActiveUser(principal.userId());
        Reservation reservation = loadReservationOrThrow(reservationId);
        assertProviderOrAdmin(principal, reservation);

        if (reservation.getStatus() == ReservationStatus.CANCELLED) {
            throw new SettlementConflictException(
                    "Cannot record damage deductions on a cancelled reservation.");
        }

        // Ensure draft settlement exists before adding deduction
        RentalSettlement settlement = settlementRepository.findWithDetailsByReservationId(reservationId)
                .orElseGet(() -> {
                    calculateOrRecalculateSettlement(principal, reservationId, new CalculateSettlementRequest(null, false));
                    return settlementRepository.findWithDetailsByReservationId(reservationId).orElseThrow();
                });

        if (settlement.isFinalized()) {
            throw new SettlementConflictException(
                    "Cannot add damage deductions after settlement has been finalized.");
        }

        RentalItem rentalItem = null;
        if (request.rentalItemId() != null) {
            List<ReservationItem> resItems = reservationItemRepository
                    .findAllByReservationIdOrderByCreatedAtAsc(reservation.getId());
            rentalItem = resItems.stream()
                    .map(ReservationItem::getRentalItem)
                    .filter(item -> item.getId().equals(request.rentalItemId()))
                    .findFirst()
                    .orElseThrow(() -> new PricingValidationException(
                            "Specified rental item does not belong to this reservation.",
                            Map.of("rentalItemId", "Rental item is not part of this reservation.")
                    ));
        }

        ConditionInspection inspection = null;
        if (request.inspectionId() != null) {
            inspection = inspectionRepository
                    .findWithDetailsByIdAndReservationId(request.inspectionId(), reservation.getId())
                    .orElseThrow(() -> new PricingValidationException(
                            "Specified condition inspection does not belong to this reservation.",
                            Map.of("inspectionId", "Inspection record was not found for this reservation.")
                    ));
        }

        SettlementLineItem deduction = new SettlementLineItem(
                settlement,
                SettlementLineType.DAMAGE_DEDUCTION,
                request.amount().setScale(2, RoundingMode.HALF_UP),
                request.reason().trim(),
                rentalItem,
                inspection,
                actor
        );
        lineItemRepository.saveAndFlush(deduction);

        // Recalculate totals immediately so breakdown & final refund/due stay consistent
        return calculateOrRecalculateSettlement(
                principal,
                reservationId,
                new CalculateSettlementRequest(settlement.getActualReturnAt(), false)
        );
    }

    @Transactional(readOnly = true)
    public RentalSettlementResponse getSettlement(
            AuthenticatedUserPrincipal principal,
            UUID reservationId
    ) {
        requireActiveUser(principal.userId());
        Reservation reservation = loadReservationOrThrow(reservationId);
        assertParticipantOrAdmin(principal, reservation);

        RentalSettlement settlement = settlementRepository.findWithDetailsByReservationId(reservationId)
                .orElseThrow(SettlementNotFoundException::new);
        return toSettlementResponse(settlement);
    }

    private void replaceAutoGeneratedLine(
            RentalSettlement settlement,
            SettlementLineType type,
            BigDecimal amount,
            String description,
            User actor
    ) {
        List<SettlementLineItem> existing = lineItemRepository
                .findAllBySettlementIdAndLineType(settlement.getId(), type);
        if (!existing.isEmpty()) {
            lineItemRepository.deleteAll(existing);
            lineItemRepository.flush();
        }
        if (amount != null && amount.compareTo(BigDecimal.ZERO) > 0 && description != null) {
            lineItemRepository.saveAndFlush(new SettlementLineItem(
                    settlement,
                    type,
                    amount.setScale(2, RoundingMode.HALF_UP),
                    description,
                    null,
                    null,
                    actor
            ));
        }
    }

    private BigDecimal sumLineItemsByType(UUID settlementId, SettlementLineType type) {
        return lineItemRepository.findAllBySettlementIdAndLineType(settlementId, type)
                .stream()
                .map(SettlementLineItem::getAmount)
                .reduce(ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }

    private ReservationChargeBreakdown buildFallbackBreakdown(Reservation reservation) {
        BigDecimal rental = reservation.getTotalRentalAmount().setScale(2, RoundingMode.HALF_UP);
        BigDecimal deposit = reservation.getTotalDepositAmount().setScale(2, RoundingMode.HALF_UP);
        return new ReservationChargeBreakdown(
                reservation,
                null,
                reservation.getRentalDays(),
                RentalRateUnit.DAILY,
                rental,
                AdvancePaymentType.PERCENTAGE,
                ZERO,
                ZERO,
                rental,
                deposit,
                null,
                ZERO,
                ZERO,
                LateFeeUnit.DAILY,
                rental.add(deposit)
        );
    }

    private RentalSettlementResponse toSettlementResponse(RentalSettlement settlement) {
        List<SettlementLineItemResponse> lines = lineItemRepository
                .findAllBySettlementIdOrderByRecordedAtAsc(settlement.getId())
                .stream()
                .map(SettlementLineItemResponse::from)
                .toList();
        return RentalSettlementResponse.from(settlement, lines);
    }

    private Reservation loadReservationOrThrow(UUID reservationId) {
        return reservationRepository.findWithDetailsById(reservationId)
                .orElseThrow(ReservationNotFoundException::new);
    }

    private void assertParticipantOrAdmin(AuthenticatedUserPrincipal principal, Reservation reservation) {
        if (isAdmin(principal)) {
            return;
        }
        boolean isCustomer = reservation.getCustomer().getId().equals(principal.userId());
        boolean isProvider = reservation.getProviderUser().getId().equals(principal.userId());
        if (!isCustomer && !isProvider) {
            throw new PricingAccessDeniedException(
                    "You do not have permission to view financial details for this reservation.");
        }
    }

    private void assertProviderOrAdmin(AuthenticatedUserPrincipal principal, Reservation reservation) {
        if (isAdmin(principal)) {
            return;
        }
        if (!reservation.getProviderUser().getId().equals(principal.userId())) {
            throw new PricingAccessDeniedException(
                    "Only the provider associated with this reservation can manage settlement calculations.");
        }
    }

    private User requireActiveUser(UUID userId) {
        User user = userRepository.findWithRolesById(userId)
                .orElseThrow(() -> new PricingAccessDeniedException("Account is not active."));
        if (!user.isActive()) {
            throw new PricingAccessDeniedException("Inactive accounts cannot access pricing or settlements.");
        }
        return user;
    }

    private static boolean isAdmin(AuthenticatedUserPrincipal principal) {
        return principal.roles().contains(RoleCode.ADMIN);
    }
}
