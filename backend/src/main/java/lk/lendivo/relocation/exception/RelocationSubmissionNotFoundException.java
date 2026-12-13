package lk.lendivo.relocation.exception;

public class RelocationSubmissionNotFoundException extends RuntimeException {
    public RelocationSubmissionNotFoundException() {
        super("Relocation submission was not found.");
    }
}
