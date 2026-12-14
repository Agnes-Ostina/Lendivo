package lk.lendivo.provider.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import lk.lendivo.identity.domain.User;
import lk.lendivo.identity.repository.UserRepository;
import lk.lendivo.identity.security.AuthenticatedUserPrincipal;
import lk.lendivo.identity.service.InvalidCredentialsException;
import lk.lendivo.notification.service.WorkflowNotificationPublisher;
import lk.lendivo.provider.domain.ProviderProfile;
import lk.lendivo.provider.domain.ProviderType;
import lk.lendivo.provider.exception.DuplicateProviderProfileException;
import lk.lendivo.provider.exception.ImmutableProviderFieldException;
import lk.lendivo.provider.exception.ProviderOwnershipException;
import lk.lendivo.provider.exception.ProviderProfileNotFoundException;
import lk.lendivo.provider.exception.ProviderRoleMismatchException;
import lk.lendivo.provider.exception.ProviderValidationException;
import lk.lendivo.provider.repository.ProviderProfileRepository;
import lk.lendivo.provider.web.dto.CreateProviderProfileRequest;
import lk.lendivo.provider.web.dto.ProviderOnboardingStatusResponse;
import lk.lendivo.provider.web.dto.ProviderProfileResponse;
import lk.lendivo.provider.web.dto.UpdateProviderProfileRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProviderProfileService {

    // Sri Lankan NIC format: 9 digits + V/X (old format) or 12 digits (new format).
    // This validates format only and is NOT government identity verification.
    private static final Pattern SRI_LANKAN_NIC_PATTERN = Pattern.compile("^(?:[0-9]{9}[VvXx]|[0-9]{12})$");
    private static final Pattern POSTAL_CODE_PATTERN = Pattern.compile("^[A-Za-z0-9\\-\\s]{3,20}$");

    private final ProviderProfileRepository providerProfileRepository;
    private final UserRepository userRepository;
    private final WorkflowNotificationPublisher notificationPublisher;

    public ProviderProfileService(
            ProviderProfileRepository providerProfileRepository,
            UserRepository userRepository,
            WorkflowNotificationPublisher notificationPublisher
    ) {
        this.providerProfileRepository = providerProfileRepository;
        this.userRepository = userRepository;
        this.notificationPublisher = notificationPublisher;
    }

    @Transactional
    public ProviderProfileResponse createProfile(
            AuthenticatedUserPrincipal principal,
            CreateProviderProfileRequest request
    ) {
        if (request.userId() != null && !request.userId().equals(principal.userId())) {
            throw new ProviderOwnershipException();
        }
        if (request.verificationStatus() != null && !request.verificationStatus().isBlank()) {
            throw new ImmutableProviderFieldException("Verification status cannot be set by providers.");
        }

        ProviderType providerType = request.providerType();
        assertUserHasProviderRole(principal, providerType);

        User user = userRepository.findWithRolesById(principal.userId())
                .filter(User::isActive)
                .orElseThrow(InvalidCredentialsException::new);

        if (!user.getRoles().stream().anyMatch(role -> role.getRoleCode() == providerType.toRoleCode())) {
            throw new ProviderRoleMismatchException();
        }

        if (providerProfileRepository.existsByUserIdAndProviderType(principal.userId(), providerType)) {
            throw new DuplicateProviderProfileException();
        }

        NormalizedProviderFields fields = validateAndNormalizeProviderFields(
                providerType,
                request.displayName(),
                request.contactPersonName(),
                request.contactEmail(),
                request.contactPhone(),
                request.addressLine(),
                request.city(),
                request.district(),
                request.postalCode(),
                request.description(),
                request.nicNumber()
        );

        ProviderProfile profile = new ProviderProfile(
                user,
                providerType,
                fields.displayName(),
                fields.contactPersonName(),
                fields.contactEmail(),
                fields.contactPhone(),
                fields.addressLine(),
                fields.city(),
                fields.district(),
                fields.postalCode(),
                fields.description(),
                fields.nicNumber()
        );

        try {
            ProviderProfile saved = providerProfileRepository.saveAndFlush(profile);
            notificationPublisher.notifyProviderProfileSubmitted(saved);
            return ProviderProfileResponse.from(saved);
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateProviderProfileException();
        }
    }

    @Transactional(readOnly = true)
    public ProviderProfileResponse getProfile(
            AuthenticatedUserPrincipal principal,
            ProviderType requestedType
    ) {
        ProviderType providerType = resolveProviderType(principal, requestedType);
        ProviderProfile profile = providerProfileRepository
                .findByUserIdAndProviderType(principal.userId(), providerType)
                .orElseThrow(ProviderProfileNotFoundException::new);
        return ProviderProfileResponse.from(profile);
    }

    @Transactional(readOnly = true)
    public ProviderOnboardingStatusResponse getStatus(
            AuthenticatedUserPrincipal principal,
            ProviderType requestedType
    ) {
        ProviderType providerType = resolveProviderType(principal, requestedType);
        return providerProfileRepository
                .findByUserIdAndProviderType(principal.userId(), providerType)
                .map(ProviderOnboardingStatusResponse::from)
                .orElseGet(() -> ProviderOnboardingStatusResponse.notOnboarded(providerType));
    }

    @Transactional
    public ProviderProfileResponse updateProfile(
            AuthenticatedUserPrincipal principal,
            ProviderType requestedType,
            UpdateProviderProfileRequest request
    ) {
        if (request.userId() != null && !request.userId().equals(principal.userId())) {
            throw new ProviderOwnershipException();
        }
        if (request.verificationStatus() != null && !request.verificationStatus().isBlank()) {
            throw new ImmutableProviderFieldException("Verification status cannot be modified by providers.");
        }

        ProviderType providerType = resolveProviderType(principal, requestedType);
        ProviderProfile profile = providerProfileRepository
                .findByUserIdAndProviderType(principal.userId(), providerType)
                .orElseThrow(ProviderProfileNotFoundException::new);

        if (request.providerType() != null && !request.providerType().isBlank()) {
            String normalizedAttempt = request.providerType().trim().toUpperCase(Locale.ROOT);
            if (!profile.getProviderType().name().equals(normalizedAttempt)) {
                throw new ImmutableProviderFieldException(
                        "Provider type cannot be changed after profile creation.");
            }
        }

        NormalizedProviderFields fields = validateAndNormalizeProviderFields(
                profile.getProviderType(),
                request.displayName(),
                request.contactPersonName(),
                request.contactEmail(),
                request.contactPhone(),
                request.addressLine(),
                request.city(),
                request.district(),
                request.postalCode(),
                request.description(),
                request.nicNumber()
        );

        profile.updateDetails(
                fields.displayName(),
                fields.contactPersonName(),
                fields.contactEmail(),
                fields.contactPhone(),
                fields.addressLine(),
                fields.city(),
                fields.district(),
                fields.postalCode(),
                fields.description(),
                fields.nicNumber()
        );

        ProviderProfile saved = providerProfileRepository.saveAndFlush(profile);
        return ProviderProfileResponse.from(saved);
    }

    private void assertUserHasProviderRole(AuthenticatedUserPrincipal principal, ProviderType providerType) {
        if (!principal.roles().contains(providerType.toRoleCode())) {
            throw new ProviderRoleMismatchException();
        }
    }

    private ProviderType resolveProviderType(
            AuthenticatedUserPrincipal principal,
            ProviderType requestedType
    ) {
        if (requestedType != null) {
            assertUserHasProviderRole(principal, requestedType);
            return requestedType;
        }

        List<ProviderType> assignedProviderTypes = principal.roles().stream()
                .map(ProviderType::fromRoleCode)
                .flatMap(java.util.Optional::stream)
                .sorted()
                .toList();

        if (assignedProviderTypes.isEmpty()) {
            throw new ProviderRoleMismatchException();
        }
        if (assignedProviderTypes.size() > 1) {
            throw new ProviderValidationException(
                    "Multiple provider roles are assigned to this account. Specify the providerType query parameter.",
                    Map.of("providerType", "Specify providerType when managing multiple provider profiles.")
            );
        }
        return assignedProviderTypes.getFirst();
    }

    private NormalizedProviderFields validateAndNormalizeProviderFields(
            ProviderType providerType,
            String displayName,
            String contactPersonName,
            String contactEmail,
            String contactPhone,
            String addressLine,
            String city,
            String district,
            String postalCode,
            String description,
            String nicNumber
    ) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();

        String cleanDisplayName = displayName.trim();
        String cleanContactPerson = normalizeOptional(contactPersonName);
        String cleanEmail = contactEmail.trim().toLowerCase(Locale.ROOT);
        String cleanPhone = contactPhone.trim();
        String cleanAddress = addressLine.trim();
        String cleanCity = city.trim();
        String cleanDistrict = district.trim();
        String cleanPostalCode = normalizeOptional(postalCode);
        String cleanDescription = normalizeOptional(description);
        String cleanNic = normalizeOptional(nicNumber);

        if (providerType == ProviderType.SHOP_OWNER && cleanContactPerson == null) {
            fieldErrors.put("contactPersonName", "Contact person name is required for shop owners.");
        }

        if (cleanPostalCode != null && !POSTAL_CODE_PATTERN.matcher(cleanPostalCode).matches()) {
            fieldErrors.put("postalCode", "Postal code must contain 3 to 20 letters, numbers, spaces, or hyphens.");
        }

        if (providerType == ProviderType.INDIVIDUAL_LENDER) {
            if (cleanNic == null) {
                fieldErrors.put("nicNumber", "NIC number is required for individual lender review.");
            } else {
                String normalizedNic = cleanNic.toUpperCase(Locale.ROOT);
                if (!SRI_LANKAN_NIC_PATTERN.matcher(normalizedNic).matches()) {
                    fieldErrors.put(
                            "nicNumber",
                            "Enter a valid Sri Lankan NIC format (9 digits followed by V/X, or 12 digits)."
                    );
                } else {
                    cleanNic = normalizedNic;
                }
            }
        } else {
            cleanNic = null;
        }

        if (!fieldErrors.isEmpty()) {
            throw new ProviderValidationException("Validation failed.", fieldErrors);
        }

        return new NormalizedProviderFields(
                cleanDisplayName,
                cleanContactPerson,
                cleanEmail,
                cleanPhone,
                cleanAddress,
                cleanCity,
                cleanDistrict,
                cleanPostalCode,
                cleanDescription,
                cleanNic
        );
    }

    private static String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private record NormalizedProviderFields(
            String displayName,
            String contactPersonName,
            String contactEmail,
            String contactPhone,
            String addressLine,
            String city,
            String district,
            String postalCode,
            String description,
            String nicNumber
    ) {
    }
}
