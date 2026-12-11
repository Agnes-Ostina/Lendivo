package lk.lendivo.shop.exception;

public class ShopNotFoundException extends RuntimeException {

    public ShopNotFoundException() {
        super("Rental shop was not found.");
    }
}
