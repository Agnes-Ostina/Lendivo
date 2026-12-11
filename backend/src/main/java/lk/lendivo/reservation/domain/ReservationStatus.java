package lk.lendivo.reservation.domain;

import java.util.EnumSet;
import java.util.Set;

public enum ReservationStatus {
    RESERVED,
    ADVANCE_PAID,
    RENTED,
    RETURNED,
    QUALITY_TEST,
    FINAL_SETTLEMENT,
    CANCELLED;

    public static final Set<ReservationStatus> INVENTORY_CONSUMING_STATUSES =
            EnumSet.of(RESERVED, ADVANCE_PAID, RENTED);

    public boolean consumesInventory() {
        return INVENTORY_CONSUMING_STATUSES.contains(this);
    }

    public boolean isCancellable() {
        return this == RESERVED || this == ADVANCE_PAID;
    }

    public ReservationStatus nextOperationalStatus() {
        return switch (this) {
            case RESERVED -> ADVANCE_PAID;
            case ADVANCE_PAID -> RENTED;
            case RENTED -> RETURNED;
            case RETURNED -> QUALITY_TEST;
            case QUALITY_TEST -> FINAL_SETTLEMENT;
            case FINAL_SETTLEMENT, CANCELLED -> null;
        };
    }

    public boolean canTransitionOperationallyTo(ReservationStatus target) {
        if (target == null) {
            return false;
        }
        return target == nextOperationalStatus();
    }
}
