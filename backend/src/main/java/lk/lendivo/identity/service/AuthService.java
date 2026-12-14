package lk.lendivo.identity.service;

import java.util.Locale;
import java.util.UUID;
import lk.lendivo.identity.domain.Role;
import lk.lendivo.identity.domain.RoleCode;
import lk.lendivo.identity.domain.User;
import lk.lendivo.identity.repository.RoleRepository;
import lk.lendivo.identity.repository.UserRepository;
import lk.lendivo.identity.security.JwtService;
import lk.lendivo.identity.web.dto.AuthResponse;
import lk.lendivo.identity.web.dto.LoginRequest;
import lk.lendivo.identity.web.dto.RegisterRequest;
import lk.lendivo.identity.web.dto.UserProfileResponse;
import lk.lendivo.notification.service.WorkflowNotificationPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final WorkflowNotificationPublisher notificationPublisher;
    private final String dummyPasswordHash;

    public AuthService(
            UserRepository userRepository,
            RoleRepository roleRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            WorkflowNotificationPublisher notificationPublisher
    ) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.notificationPublisher = notificationPublisher;
        this.dummyPasswordHash = passwordEncoder.encode("lendivo-timing-defense-placeholder");
    }

    @Transactional
    public UserProfileResponse register(RegisterRequest request) {
        String normalizedEmail = normalizeEmail(request.email());
        RoleCode requestedRole = resolveRegistrationRole(request.role());

        if (!requestedRole.isSelfRegistrable()) {
            throw new ForbiddenRoleRegistrationException();
        }

        if (userRepository.existsByNormalizedEmail(normalizedEmail)) {
            throw new DuplicateEmailException();
        }

        Role role = roleRepository.findByRoleCode(requestedRole)
                .orElseThrow(() -> new IllegalStateException("Required role record is missing: " + requestedRole));

        String passwordHash = passwordEncoder.encode(request.password());
        String normalizedFullName = request.fullName().trim();
        String normalizedPhone = normalizeOptionalText(request.phoneNumber());

        User user = new User(normalizedFullName, normalizedEmail, passwordHash, normalizedPhone);
        user.addRole(role);

        try {
            User saved = userRepository.saveAndFlush(user);
            notificationPublisher.notifyAccountRegistered(saved, requestedRole);
            return UserProfileResponse.from(saved);
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateEmailException();
        }
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = normalizeEmail(request.email());
        User user = userRepository.findWithRolesByNormalizedEmail(normalizedEmail).orElse(null);

        if (user == null) {
            passwordEncoder.matches(request.password(), dummyPasswordHash);
            throw new InvalidCredentialsException();
        }

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash()) || !user.isActive()) {
            throw new InvalidCredentialsException();
        }

        String accessToken = jwtService.generateToken(user);
        return new AuthResponse(
                accessToken,
                "Bearer",
                jwtService.getExpirationSeconds(),
                UserProfileResponse.from(user)
        );
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getCurrentUser(UUID userId) {
        User user = userRepository.findWithRolesById(userId)
                .filter(User::isActive)
                .orElseThrow(InvalidCredentialsException::new);
        return UserProfileResponse.from(user);
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeOptionalText(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private RoleCode resolveRegistrationRole(String rawRole) {
        if (rawRole == null || rawRole.isBlank()) {
            return RoleCode.CUSTOMER;
        }
        try {
            return RoleCode.valueOf(rawRole.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new InvalidRoleException();
        }
    }
}
