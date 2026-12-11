package lk.lendivo.shop.web.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record UpdateShopRequest(
        @NotBlank(message = "Shop name is required.")
        @Size(max = 150, message = "Shop name must not exceed 150 characters.")
        String name,

        @Size(max = 2000, message = "Description must not exceed 2000 characters.")
        String description,

        @NotBlank(message = "Contact phone number is required.")
        @Size(max = 30, message = "Contact phone number must not exceed 30 characters.")
        @Pattern(
                regexp = "^[+0-9][0-9\\s\\-()]{6,29}$",
                message = "Contact phone number must be a valid phone number."
        )
        String contactPhone,

        @Email(message = "Contact email must be a valid email address.")
        @Size(max = 255, message = "Contact email must not exceed 255 characters.")
        String contactEmail,

        @Size(max = 4000, message = "Rental terms must not exceed 4000 characters.")
        String rentalTerms,

        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        UUID providerProfileId
) {
    public UpdateShopRequest {
        contactPhone = contactPhone == null ? null : contactPhone.trim();
        contactEmail = contactEmail == null || contactEmail.isBlank() ? null : contactEmail.trim();
    }
}
