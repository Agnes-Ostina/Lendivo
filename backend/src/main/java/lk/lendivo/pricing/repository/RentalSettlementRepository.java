package lk.lendivo.pricing.repository;

import java.util.Optional;
import java.util.UUID;
import lk.lendivo.pricing.domain.RentalSettlement;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RentalSettlementRepository extends JpaRepository<RentalSettlement, UUID> {

    @EntityGraph(attributePaths = {
            "reservation",
            "reservation.customer",
            "reservation.providerUser",
            "calculatedByUser",
            "finalizedByUser"
    })
    Optional<RentalSettlement> findWithDetailsByReservationId(UUID reservationId);
}
