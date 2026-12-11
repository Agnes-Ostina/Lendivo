package lk.lendivo.reservation.web.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record CreateReservationRequest(
        @NotEmpty(message = "At least one rental item is required.")
        @Size(max = 20, message = "A reservation cannot contain more than 20 line items.")
        @Valid
        List<CreateReservationItemRequest> items,

        @NotNull(message = "Start date is required.")
        LocalDate startDate,

        @NotNull(message = "End date is required.")
        LocalDate endDate,

        @Size(max = 1000, message = "Notes must not exceed 1000 characters.")
        String notes,

        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        UUID customerId
) {
}
