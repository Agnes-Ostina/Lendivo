package lk.lendivo.inspection.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lk.lendivo.inspection.domain.ConditionInspection;
import lk.lendivo.inspection.domain.InspectionType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConditionInspectionRepository extends JpaRepository<ConditionInspection, UUID> {

    @EntityGraph(attributePaths = {
            "reservation",
            "reservation.customer",
            "reservation.providerUser",
            "reservationItem",
            "rentalItem",
            "initiatedByUser",
            "completedByUser"
    })
    Optional<ConditionInspection> findWithDetailsByIdAndReservationId(UUID id, UUID reservationId);

    @EntityGraph(attributePaths = {
            "reservation",
            "reservationItem",
            "rentalItem",
            "initiatedByUser",
            "completedByUser"
    })
    List<ConditionInspection> findAllByReservationIdOrderByCreatedAtAsc(UUID reservationId);

    @EntityGraph(attributePaths = {
            "reservation",
            "reservationItem",
            "rentalItem",
            "initiatedByUser",
            "completedByUser"
    })
    List<ConditionInspection> findAllByReservationIdAndInspectionTypeOrderByCreatedAtAsc(
            UUID reservationId,
            InspectionType inspectionType
    );

    @EntityGraph(attributePaths = {
            "reservation",
            "reservationItem",
            "rentalItem",
            "initiatedByUser",
            "completedByUser"
    })
    Optional<ConditionInspection> findByReservationIdAndRentalItemIdAndInspectionType(
            UUID reservationId,
            UUID rentalItemId,
            InspectionType inspectionType
    );

    boolean existsByReservationIdAndRentalItemIdAndInspectionType(
            UUID reservationId,
            UUID rentalItemId,
            InspectionType inspectionType
    );
}
