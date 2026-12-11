package lk.lendivo.reservation.repository;

import java.util.List;
import java.util.UUID;
import lk.lendivo.reservation.domain.ReservationStatusHistory;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReservationStatusHistoryRepository extends JpaRepository<ReservationStatusHistory, UUID> {

    @EntityGraph(attributePaths = {"changedByUser"})
    List<ReservationStatusHistory> findAllByReservationIdOrderByChangedAtAsc(UUID reservationId);
}
