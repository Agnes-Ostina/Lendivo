package lk.lendivo.provider.exception;

public class ProviderRoleMismatchException extends RuntimeException {

    public ProviderRoleMismatchException() {
        super("The requested provider type does not match your assigned account role.");
    }
}
