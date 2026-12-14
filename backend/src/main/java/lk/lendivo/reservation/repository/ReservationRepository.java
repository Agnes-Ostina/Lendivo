package lk.lendivo.reservation.repository;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lk.lendivo.reservation.domain.Reservation;
import lk.lendivo.reservation.domain.ReservationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReservationRepository
        extends JpaRepository<Reservation, UUID>, JpaSpecificationExecutor<Reservation> {

    @Override
    @EntityGraph(attributePaths = {
            "customer",
            "providerUser",
            "shop",
            "providerProfile"
    })
    Page<Reservation> findAll(Specification<Reservation> spec, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Reservation r WHERE r.id = :id")
    Optional<Reservation> findByIdForUpdate(@Param("id") UUID id);

    @EntityGraph(attributePaths = {
            "customer",
            "providerUser",
            "shop",
            "providerProfile"
    })
    Optional<Reservation> findWithDetailsById(UUID id);

    @EntityGraph(attributePaths = {
            "customer",
            "providerUser",
            "shop",
            "providerProfile"
    })
    Page<Reservation> findByCustomerIdOrderByCreatedAtDesc(UUID customerId, Pageable pageable);

    @EntityGraph(attributePaths = {
            "customer",
            "providerUser",
            "shop",
            "providerProfile"
    })
    Page<Reservation> findByCustomerIdAndStatusOrderByCreatedAtDesc(
            UUID customerId,
            ReservationStatus status,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {
            "customer",
            "providerUser",
            "shop",
            "providerProfile"
    })
    Page<Reservation> findByProviderUserIdOrderByCreatedAtDesc(UUID providerUserId, Pageable pageable);

    @EntityGraph(attributePaths = {
            "customer",
            "providerUser",
            "shop",
            "providerProfile"
    })
    Page<Reservation> findByProviderUserIdAndStatusOrderByCreatedAtDesc(
            UUID providerUserId,
            ReservationStatus status,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {
            "customer",
            "providerUser",
            "shop",
            "providerProfile"
    })
    Page<Reservation> findAllByOrderByCreatedAtDesc(Pageable pageable);

    @EntityGraph(attributePaths = {
            "customer",
            "providerUser",
            "shop",
            "providerProfile"
    })
    Page<Reservation> findByStatusOrderByCreatedAtDesc(ReservationStatus status, Pageable pageable);

    long countByStatus(ReservationStatus status);

    long countByCustomerId(UUID customerId);

    @EntityGraph(attributePaths = {
            "customer",
            "providerUser",
            "shop",
            "providerProfile"
    })
    List<Reservation> findByStatusInAndStartDateBetween(
            Collection<ReservationStatus> statuses,
            LocalDate from,
            LocalDate to
    );

    @EntityGraph(attributePaths = {
            "customer",
            "providerUser",
            "shop",
            "providerProfile"
    })
    List<Reservation> findByStatusAndEndDateBetween(
            ReservationStatus status,
            LocalDate from,
            LocalDate to
    );
}
