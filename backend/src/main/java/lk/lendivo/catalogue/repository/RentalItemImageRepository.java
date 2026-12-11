package lk.lendivo.catalogue.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lk.lendivo.catalogue.domain.RentalItemImage;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RentalItemImageRepository extends JpaRepository<RentalItemImage, UUID> {

    List<RentalItemImage> findAllByRentalItemIdOrderBySortOrderAscUploadedAtAsc(UUID rentalItemId);

    List<RentalItemImage> findAllByRentalItemIdInOrderByRentalItemIdAscSortOrderAscUploadedAtAsc(
            Collection<UUID> rentalItemIds
    );

    Optional<RentalItemImage> findByIdAndRentalItemId(UUID id, UUID rentalItemId);

    long countByRentalItemId(UUID rentalItemId);
}
