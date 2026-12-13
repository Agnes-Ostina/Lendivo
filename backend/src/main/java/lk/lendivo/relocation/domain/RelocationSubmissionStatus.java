package lk.lendivo.relocation.domain;

public enum RelocationSubmissionStatus {
    SUBMITTED,
    UNDER_REVIEW,
    MORE_INFORMATION_REQUIRED,
    INFORMATION_PROVIDED,
    OFFER_MADE,
    OFFER_ACCEPTED,
    OFFER_DECLINED,
    SHOP_ACCEPTED,
    REJECTED,
    WITHDRAWN,
    COMPLETED;

    public boolean isTerminal() {
        return this == REJECTED || this == WITHDRAWN || this == COMPLETED;
    }

    public boolean isSellerEditable() {
        return this == SUBMITTED || this == MORE_INFORMATION_REQUIRED || this == INFORMATION_PROVIDED;
    }

    public boolean isWithdrawable() {
        return this == SUBMITTED
                || this == UNDER_REVIEW
                || this == MORE_INFORMATION_REQUIRED
                || this == INFORMATION_PROVIDED
                || this == OFFER_MADE
                || this == OFFER_DECLINED;
    }
}
