package lk.lendivo.admin.web.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lk.lendivo.identity.domain.Role;
import lk.lendivo.identity.domain.RoleCode;
import lk.lendivo.identity.domain.User;

public record AdminUserDetailResponse(
        UUID id,
        String fullName,
        String email,
        String phoneNumber,
        String accountStatus,
        List<RoleCode> roles,
        long reservationCount,
        long paymentTransactionCount,
        List<AdminProviderSummaryResponse> providerProfiles,
        Instant createdAt,
        Instant updatedAt
) {
    public static AdminUserDetailResponse from(
            User user,
            long reservationCount,
            long paymentTransactionCount,
            List<AdminProviderSummaryResponse> providerProfiles
    ) {
        List<RoleCode> roles = user.getRoles().stream()
                .map(Role::getRoleCode)
                .sorted()
                .toList();
        return new AdminUserDetailResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getPhoneNumber(),
                user.getAccountStatus(),
                roles,
                reservationCount,
                paymentTransactionCount,
                providerProfiles,
                user.getCreatedAt(),
                user.getUpdatedAt()
        );
    }
}
