package lk.lendivo.identity.web;

import java.util.Map;
import lk.lendivo.identity.security.RoleAuthorization;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Minimal, read-only role-verification endpoints demonstrating server-side
 * Spring Security role enforcement for all five Lendivo roles.
 */
@RestController
@RequestMapping("/api/auth/access")
public class AuthorizationProbeController {

    @GetMapping("/customer")
    @PreAuthorize(RoleAuthorization.HAS_CUSTOMER)
    public Map<String, Object> customerAccess() {
        return Map.of("role", "CUSTOMER", "authorized", true);
    }

    @GetMapping("/shop-owner")
    @PreAuthorize(RoleAuthorization.HAS_SHOP_OWNER)
    public Map<String, Object> shopOwnerAccess() {
        return Map.of("role", "SHOP_OWNER", "authorized", true);
    }

    @GetMapping("/individual-lender")
    @PreAuthorize(RoleAuthorization.HAS_INDIVIDUAL_LENDER)
    public Map<String, Object> individualLenderAccess() {
        return Map.of("role", "INDIVIDUAL_LENDER", "authorized", true);
    }

    @GetMapping("/relocation-seller")
    @PreAuthorize(RoleAuthorization.HAS_RELOCATION_SELLER)
    public Map<String, Object> relocationSellerAccess() {
        return Map.of("role", "RELOCATION_SELLER", "authorized", true);
    }

    @GetMapping("/admin")
    @PreAuthorize(RoleAuthorization.HAS_ADMIN)
    public Map<String, Object> adminAccess() {
        return Map.of("role", "ADMIN", "authorized", true);
    }
}
