package lk.lendivo.inspection.exception;

public class InspectionNotFoundException extends RuntimeException {

    public InspectionNotFoundException() {
        super("Condition inspection not found.");
    }
}
