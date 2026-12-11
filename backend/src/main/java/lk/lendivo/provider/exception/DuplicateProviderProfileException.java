package lk.lendivo.provider.exception;

public class DuplicateProviderProfileException extends RuntimeException {

    public DuplicateProviderProfileException() {
        super("A provider profile already exists for this account and provider type.");
    }
}
