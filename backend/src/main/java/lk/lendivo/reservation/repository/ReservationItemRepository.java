package lk.lendivo.reservation.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import lk.lendivo.reservation.domain.ReservationItem;
import lk.lendivo.reservation.domain.ReservationStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReservationItemRepository extends JpaRepository<ReservationItem, UUID> {

    @Query("""
            select coalesce(sum(ri.quantity), 0)
            from ReservationItem ri
            join ri.reservation r
            where ri.rentalItem.id = :rentalItemId
              and r.status in :consumingStatuses
              and r.startDate < :requestedEndDate
              and r.endDate > :requestedStartDate
            """)
    int sumReservedQuantityOverlapping(
            @Param("rentalItemId") UUID rentalItemId,
            @Param("requestedStartDate") LocalDate requestedStartDate,
            @Param("requestedEndDate") LocalDate requestedEndDate,
            @Param("consumingStatuses") Collection<ReservationStatus> consumingStatuses
    );

    @EntityGraph(attributePaths = {"rentalItem"})
    List<ReservationItem> findAllByReservationIdOrderByCreatedAtAsc(UUID reservationId);

    @EntityGraph(attributePaths = {"rentalItem"})
    List<ReservationItem> findAllByReservationIdInOrderByReservationIdAscCreatedAtAsc(
            Collection<UUID> reservationIds
    );
}
