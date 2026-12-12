package lk.lendivo.reservation.web.dto;

import java.util.List;

public record ReservationPageResponse<T>(
        List<T> items,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean hasNext,
        boolean hasPrevious
) {
}
