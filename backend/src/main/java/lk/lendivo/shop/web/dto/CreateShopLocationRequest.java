package lk.lendivo.shop.web.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record CreateShopLocationRequest(
        @NotBlank(message = "Location name is required.")
        @Size(max = 150, message = "Location name must not exceed 150 characters.")
        String locationName,

        @NotBlank(message = "Address is required.")
        @Size(max = 255, message = "Address must not exceed 255 characters.")
        String addressLine,

        @NotBlank(message = "City is required.")
        @Size(max = 100, message = "City must not exceed 100 characters.")
        String city,

        @NotBlank(message = "District is required.")
        @Size(max = 100, message = "District must not exceed 100 characters.")
        String district,

        @DecimalMin(value = "-90.0", message = "Latitude must be between -90 and 90.")
        @DecimalMax(value = "90.0", message = "Latitude must be between -90 and 90.")
        BigDecimal latitude,

        @DecimalMin(value = "-180.0", message = "Longitude must be between -180 and 180.")
        @DecimalMax(value = "180.0", message = "Longitude must be between -180 and 180.")
        BigDecimal longitude,

        @Size(max = 30, message = "Contact phone number must not exceed 30 characters.")
        @Pattern(
                regexp = "^[+0-9][0-9\\s\\-()]{6,29}$",
                message = "Contact phone number must be a valid phone number."
        )
        String contactPhone,

        @NotBlank(message = "Operating hours are required.")
        @Size(max = 255, message = "Operating hours must not exceed 255 characters.")
        String operatingHours,

        Boolean primaryLocation
) {
    public CreateShopLocationRequest {
        contactPhone = contactPhone == null || contactPhone.isBlank() ? null : contactPhone.trim();
        operatingHours = operatingHours == null ? null : operatingHours.trim();
    }
}
