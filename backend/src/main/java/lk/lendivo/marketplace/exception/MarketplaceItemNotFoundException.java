package lk.lendivo.marketplace.exception;

public class MarketplaceItemNotFoundException extends RuntimeException {

    public MarketplaceItemNotFoundException() {
        super("Rental listing not found or unavailable.");
    }
}
