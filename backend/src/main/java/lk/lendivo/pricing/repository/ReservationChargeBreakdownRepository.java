package lk.lendivo.pricing.repository;

import java.util.Optional;
import java.util.UUID;
import lk.lendivo.pricing.domain.ReservationChargeBreakdown;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReservationChargeBreakdownRepository extends JpaRepository<ReservationChargeBreakdown, UUID> {

    @EntityGraph(attributePaths = {"reservation", "pricingRule"})
    Optional<ReservationChargeBreakdown> findByReservationId(UUID reservationId);
}
