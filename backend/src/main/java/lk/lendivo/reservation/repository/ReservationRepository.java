package lk.lendivo.reservation.repository;

import java.util.Optional;
import java.util.UUID;
import lk.lendivo.reservation.domain.Reservation;
import lk.lendivo.reservation.domain.ReservationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReservationRepository extends JpaRepository<Reservation, UUID> {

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
}
