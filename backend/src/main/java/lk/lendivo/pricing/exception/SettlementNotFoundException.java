package lk.lendivo.pricing.exception;

public class SettlementNotFoundException extends RuntimeException {

    public SettlementNotFoundException() {
        super("Rental settlement has not been calculated for this reservation yet.");
    }
}
