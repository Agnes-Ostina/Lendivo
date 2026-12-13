package lk.lendivo.relocation.exception;

public class RelocationImageNotFoundException extends RuntimeException {
    public RelocationImageNotFoundException() {
        super("Relocation submission image was not found.");
    }
}
