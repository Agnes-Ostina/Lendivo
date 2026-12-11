package lk.lendivo.provider.exception;

public class ProviderOwnershipException extends RuntimeException {

    public ProviderOwnershipException() {
        super("You can only manage your own provider profile.");
    }
}
