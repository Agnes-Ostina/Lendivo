package lk.lendivo.shop.exception;

public class DuplicateShopException extends RuntimeException {

    public DuplicateShopException() {
        super("An active shop with this name already exists for your account.");
    }
}
