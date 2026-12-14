package lk.lendivo.catalogue.repository;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lk.lendivo.catalogue.domain.ListingStatus;
import lk.lendivo.catalogue.domain.RentalItem;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RentalItemRepository
        extends JpaRepository<RentalItem, UUID>, JpaSpecificationExecutor<RentalItem> {

    @Override
    @EntityGraph(attributePaths = {
            "category",
            "shop",
            "shop.providerProfile",
            "shop.providerProfile.user",
            "shopLocation",
            "providerProfile",
            "providerProfile.user"
    })
    Page<RentalItem> findAll(Specification<RentalItem> spec, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from RentalItem r where r.id = :id")
    Optional<RentalItem> findByIdForUpdate(@Param("id") UUID id);

    @EntityGraph(attributePaths = {
            "category",
            "shop",
            "shop.providerProfile",
            "shop.providerProfile.user",
            "shopLocation",
            "providerProfile",
            "providerProfile.user",
            "moderatedByUser"
    })
    Optional<RentalItem> findWithDetailsById(UUID id);

    @EntityGraph(attributePaths = {
            "category",
            "shop",
            "shop.providerProfile",
            "shop.providerProfile.user",
            "shopLocation",
            "providerProfile",
            "providerProfile.user"
    })
    @Query("""
            select distinct r from RentalItem r
            left join r.shop s
            left join s.providerProfile sp
            left join r.providerProfile lp
            where sp.user.id = :userId or lp.user.id = :userId
            order by r.createdAt desc
            """)
    List<RentalItem> findAllOwnedByUserId(@Param("userId") UUID userId);

    @EntityGraph(attributePaths = {
            "category",
            "shop",
            "shop.providerProfile",
            "shop.providerProfile.user",
            "shopLocation",
            "providerProfile",
            "providerProfile.user"
    })
    List<RentalItem> findAllByOrderByCreatedAtDesc();

    long countByListingStatus(ListingStatus listingStatus);
}
