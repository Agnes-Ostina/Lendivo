package lk.lendivo.inspection.domain;

public enum InspectionStatus {
    NOT_STARTED,
    IN_PROGRESS,
    COMPLETED;

    public boolean isEditable() {
        return this == NOT_STARTED || this == IN_PROGRESS;
    }
}
