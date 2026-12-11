package lk.lendivo.reservation.web.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lk.lendivo.reservation.domain.ReservationStatus;

public record TransitionReservationStatusRequest(
        @NotNull(message = "Target status is required.")
        ReservationStatus targetStatus,

        @Size(max = 500, message = "Note must not exceed 500 characters.")
        String note
) {
}
