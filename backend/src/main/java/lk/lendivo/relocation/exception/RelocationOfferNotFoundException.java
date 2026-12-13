package lk.lendivo.relocation.exception;

public class RelocationOfferNotFoundException extends RuntimeException {
    public RelocationOfferNotFoundException() {
        super("Relocation offer was not found.");
    }
}
