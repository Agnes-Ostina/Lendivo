package lk.lendivo.identity.domain;

public enum RoleCode {
    CUSTOMER,
    SHOP_OWNER,
    INDIVIDUAL_LENDER,
    RELOCATION_SELLER,
    ADMIN;

    public boolean isSelfRegistrable() {
        return this != ADMIN;
    }

    public String asAuthority() {
        return "ROLE_" + name();
    }
}
