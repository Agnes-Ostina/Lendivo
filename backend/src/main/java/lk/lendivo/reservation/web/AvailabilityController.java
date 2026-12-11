package lk.lendivo.reservation.web;

import java.time.LocalDate;
import java.util.UUID;
import lk.lendivo.reservation.service.AvailabilityService;
import lk.lendivo.reservation.web.dto.ItemAvailabilityResponse;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/rental-items")
public class AvailabilityController {

    private final AvailabilityService availabilityService;

    public AvailabilityController(AvailabilityService availabilityService) {
        this.availabilityService = availabilityService;
    }

    @GetMapping("/{itemId}/availability")
    public ResponseEntity<ItemAvailabilityResponse> checkAvailability(
            @PathVariable UUID itemId,
            @RequestParam("startDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam("endDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(name = "quantity", required = false, defaultValue = "1") Integer quantity
    ) {
        return ResponseEntity.ok(availabilityService.checkAvailability(itemId, startDate, endDate, quantity));
    }
}
