package lk.lendivo.admin.web.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lk.lendivo.identity.domain.Role;
import lk.lendivo.identity.domain.RoleCode;
import lk.lendivo.identity.domain.User;

public record AdminUserSummaryResponse(
        UUID id,
        String fullName,
        String email,
        String phoneNumber,
        String accountStatus,
        List<RoleCode> roles,
        Instant createdAt,
        Instant updatedAt
) {
    public static AdminUserSummaryResponse from(User user) {
        List<RoleCode> roles = user.getRoles().stream()
                .map(Role::getRoleCode)
                .sorted()
                .toList();
        return new AdminUserSummaryResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getPhoneNumber(),
                user.getAccountStatus(),
                roles,
                user.getCreatedAt(),
                user.getUpdatedAt()
        );
    }
}
