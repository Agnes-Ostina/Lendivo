package lk.lendivo.shop.exception;

public class ShopLocationNotFoundException extends RuntimeException {

    public ShopLocationNotFoundException() {
        super("Shop location was not found.");
    }
}
