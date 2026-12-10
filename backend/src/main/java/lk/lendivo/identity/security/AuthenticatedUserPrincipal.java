package lk.lendivo.identity.security;

import java.util.Set;
import java.util.UUID;
import lk.lendivo.identity.domain.RoleCode;

public record AuthenticatedUserPrincipal(
        UUID userId,
        String email,
        Set<RoleCode> roles
) {
    public AuthenticatedUserPrincipal {
        roles = Set.copyOf(roles);
    }
}
