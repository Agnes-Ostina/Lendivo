package lk.lendivo.identity.web.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lk.lendivo.identity.domain.Role;
import lk.lendivo.identity.domain.User;

public record UserProfileResponse(
        UUID id,
        String fullName,
        String email,
        String phoneNumber,
        String accountStatus,
        List<String> roles,
        Instant createdAt,
        Instant updatedAt
) {
    public static UserProfileResponse from(User user) {
        List<String> roleNames = user.getRoles().stream()
                .map(Role::getRoleCode)
                .map(Enum::name)
                .sorted()
                .toList();
        return new UserProfileResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getPhoneNumber(),
                user.getAccountStatus(),
                roleNames,
                user.getCreatedAt(),
                user.getUpdatedAt()
        );
    }
}
