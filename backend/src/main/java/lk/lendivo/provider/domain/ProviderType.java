package lk.lendivo.provider.domain;

import java.util.Optional;
import lk.lendivo.identity.domain.RoleCode;

public enum ProviderType {
    SHOP_OWNER(RoleCode.SHOP_OWNER, true, true),
    INDIVIDUAL_LENDER(RoleCode.INDIVIDUAL_LENDER, true, true),
    RELOCATION_SELLER(RoleCode.RELOCATION_SELLER, false, false);

    private final RoleCode roleCode;
    private final boolean adminReviewRequired;
    private final boolean rentalListingCapable;

    ProviderType(RoleCode roleCode, boolean adminReviewRequired, boolean rentalListingCapable) {
        this.roleCode = roleCode;
        this.adminReviewRequired = adminReviewRequired;
        this.rentalListingCapable = rentalListingCapable;
    }

    public RoleCode toRoleCode() {
        return roleCode;
    }

    public boolean requiresAdminReview() {
        return adminReviewRequired;
    }

    public boolean isRentalListingCapable() {
        return rentalListingCapable;
    }

    public VerificationStatus initialVerificationStatus() {
        return adminReviewRequired ? VerificationStatus.PENDING : VerificationStatus.NOT_REQUIRED;
    }

    public static Optional<ProviderType> fromRoleCode(RoleCode roleCode) {
        if (roleCode == null) {
            return Optional.empty();
        }
        for (ProviderType type : values()) {
            if (type.roleCode == roleCode) {
                return Optional.of(type);
            }
        }
        return Optional.empty();
    }
}
