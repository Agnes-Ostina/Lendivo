package lk.lendivo.provider.exception;

public class ProviderProfileNotFoundException extends RuntimeException {

    public ProviderProfileNotFoundException() {
        super("Provider profile has not been created yet.");
    }
}
