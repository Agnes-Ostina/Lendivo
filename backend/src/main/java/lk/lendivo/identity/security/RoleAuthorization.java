package lk.lendivo.identity.security;

public final class RoleAuthorization {

    public static final String HAS_CUSTOMER = "hasRole('CUSTOMER')";
    public static final String HAS_SHOP_OWNER = "hasRole('SHOP_OWNER')";
    public static final String HAS_INDIVIDUAL_LENDER = "hasRole('INDIVIDUAL_LENDER')";
    public static final String HAS_RELOCATION_SELLER = "hasRole('RELOCATION_SELLER')";
    public static final String HAS_ADMIN = "hasRole('ADMIN')";
    public static final String HAS_ANY_PROVIDER = "hasAnyRole('SHOP_OWNER', 'INDIVIDUAL_LENDER')";
    public static final String HAS_PROVIDER_PROFILE_ROLE =
            "hasAnyRole('SHOP_OWNER', 'INDIVIDUAL_LENDER', 'RELOCATION_SELLER')";
    public static final String HAS_SHOP_OWNER_OR_ADMIN = "hasAnyRole('SHOP_OWNER', 'ADMIN')";
    public static final String HAS_ANY_PROVIDER_OR_ADMIN =
            "hasAnyRole('SHOP_OWNER', 'INDIVIDUAL_LENDER', 'ADMIN')";

    private RoleAuthorization() {
    }
}
