package lk.lendivo.shop.exception;

public class DuplicateShopLocationException extends RuntimeException {

    public DuplicateShopLocationException() {
        super("An active location with this name already exists for this shop.");
    }
}
