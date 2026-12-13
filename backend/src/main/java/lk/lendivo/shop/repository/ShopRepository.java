package lk.lendivo.shop.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lk.lendivo.shop.domain.Shop;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ShopRepository extends JpaRepository<Shop, UUID> {

    @EntityGraph(attributePaths = {"providerProfile", "providerProfile.user"})
    List<Shop> findAllByProviderProfileIdOrderByCreatedAtDesc(UUID providerProfileId);

    @EntityGraph(attributePaths = {"providerProfile", "providerProfile.user"})
    List<Shop> findAllByOrderByCreatedAtDesc();

    @EntityGraph(attributePaths = {"providerProfile", "providerProfile.user"})
    Optional<Shop> findWithOwnerById(UUID id);

    @EntityGraph(attributePaths = {"providerProfile", "providerProfile.user"})
    @Query("""
            select s from Shop s
            where s.status = lk.lendivo.shop.domain.ShopStatus.ACTIVE
              and s.providerProfile.verificationStatus = lk.lendivo.provider.domain.VerificationStatus.APPROVED
            order by s.name asc
            """)
    List<Shop> findAllParticipatingRelocationShops();

    @EntityGraph(attributePaths = {"providerProfile", "providerProfile.user"})
    @Query("""
            select s from Shop s
            where s.providerProfile.user.id = :userId
            order by s.createdAt desc
            """)
    List<Shop> findAllByOwnerUserId(@Param("userId") UUID userId);

    @Query("""
            select count(s) > 0 from Shop s
            where s.providerProfile.id = :providerProfileId
              and s.status = lk.lendivo.shop.domain.ShopStatus.ACTIVE
              and lower(trim(s.name)) = :normalizedName
              and (:excludeId is null or s.id <> :excludeId)
            """)
    boolean existsActiveByProviderAndNormalizedName(
            @Param("providerProfileId") UUID providerProfileId,
            @Param("normalizedName") String normalizedName,
            @Param("excludeId") UUID excludeId
    );
}
