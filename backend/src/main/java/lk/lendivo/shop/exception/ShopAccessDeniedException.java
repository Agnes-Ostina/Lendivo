package lk.lendivo.shop.exception;

public class ShopAccessDeniedException extends RuntimeException {

    public ShopAccessDeniedException(String message) {
        super(message);
    }
}
