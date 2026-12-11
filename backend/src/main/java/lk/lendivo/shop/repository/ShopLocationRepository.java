package lk.lendivo.shop.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lk.lendivo.shop.domain.ShopLocation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ShopLocationRepository extends JpaRepository<ShopLocation, UUID> {

    List<ShopLocation> findAllByShopIdOrderByPrimaryLocationDescCreatedAtAsc(UUID shopId);

    Optional<ShopLocation> findByIdAndShopId(UUID id, UUID shopId);

    @Query("""
            select count(l) > 0 from ShopLocation l
            where l.shop.id = :shopId
              and l.status = lk.lendivo.shop.domain.ShopStatus.ACTIVE
              and lower(trim(l.locationName)) = :normalizedName
              and (:excludeId is null or l.id <> :excludeId)
            """)
    boolean existsActiveByShopAndNormalizedName(
            @Param("shopId") UUID shopId,
            @Param("normalizedName") String normalizedName,
            @Param("excludeId") UUID excludeId
    );

    @Query("""
            select count(l) from ShopLocation l
            where l.shop.id = :shopId
              and l.status = lk.lendivo.shop.domain.ShopStatus.ACTIVE
            """)
    long countActiveByShopId(@Param("shopId") UUID shopId);

    @Modifying(flushAutomatically = true, clearAutomatically = false)
    @Query("""
            update ShopLocation l
            set l.primaryLocation = false
            where l.shop.id = :shopId
              and l.primaryLocation = true
              and (:excludeId is null or l.id <> :excludeId)
            """)
    void clearPrimaryForShop(@Param("shopId") UUID shopId, @Param("excludeId") UUID excludeId);

    void deleteAllByShopId(UUID shopId);
}
