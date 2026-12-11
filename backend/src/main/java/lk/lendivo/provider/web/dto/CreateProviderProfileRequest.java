package lk.lendivo.provider.web.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import lk.lendivo.provider.domain.ProviderType;

public record CreateProviderProfileRequest(
        @NotNull(message = "Provider type is required.")
        ProviderType providerType,

        @NotBlank(message = "Display name is required.")
        @Size(max = 150, message = "Display name must not exceed 150 characters.")
        String displayName,

        @Size(max = 150, message = "Contact person name must not exceed 150 characters.")
        String contactPersonName,

        @NotBlank(message = "Contact email is required.")
        @Email(message = "Contact email must be a valid email address.")
        @Size(max = 255, message = "Contact email must not exceed 255 characters.")
        String contactEmail,

        @NotBlank(message = "Contact phone number is required.")
        @Size(max = 30, message = "Contact phone number must not exceed 30 characters.")
        @Pattern(
                regexp = "^[+0-9][0-9\\s\\-()]{6,29}$",
                message = "Contact phone number must be a valid phone number."
        )
        String contactPhone,

        @NotBlank(message = "Address is required.")
        @Size(max = 255, message = "Address must not exceed 255 characters.")
        String addressLine,

        @NotBlank(message = "City is required.")
        @Size(max = 100, message = "City must not exceed 100 characters.")
        String city,

        @NotBlank(message = "District is required.")
        @Size(max = 100, message = "District must not exceed 100 characters.")
        String district,

        @Size(max = 20, message = "Postal code must not exceed 20 characters.")
        String postalCode,

        @Size(max = 1000, message = "Description must not exceed 1000 characters.")
        String description,

        @Size(max = 20, message = "NIC number must not exceed 20 characters.")
        String nicNumber,

        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        UUID userId,

        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        String verificationStatus
) {
    public CreateProviderProfileRequest {
        contactEmail = contactEmail == null ? null : contactEmail.trim();
        contactPhone = contactPhone == null ? null : contactPhone.trim();
    }
}
