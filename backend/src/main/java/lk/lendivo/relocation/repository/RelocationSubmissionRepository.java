package lk.lendivo.relocation.repository;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lk.lendivo.relocation.domain.RelocationSubmission;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RelocationSubmissionRepository extends JpaRepository<RelocationSubmission, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM RelocationSubmission s WHERE s.id = :id")
    Optional<RelocationSubmission> findByIdForUpdate(@Param("id") UUID id);

    @EntityGraph(attributePaths = {
            "sellerUser",
            "sellerProfile",
            "assignedShop",
            "assignedShop.providerProfile",
            "assignedShop.providerProfile.user",
            "category",
            "convertedRentalItem",
            "convertedByUser"
    })
    Optional<RelocationSubmission> findWithDetailsById(UUID id);

    @EntityGraph(attributePaths = {
            "sellerUser",
            "assignedShop",
            "assignedShop.providerProfile",
            "assignedShop.providerProfile.user",
            "category",
            "convertedRentalItem"
    })
    List<RelocationSubmission> findAllBySellerUserIdOrderByCreatedAtDesc(UUID sellerUserId);

    @EntityGraph(attributePaths = {
            "sellerUser",
            "assignedShop",
            "assignedShop.providerProfile",
            "assignedShop.providerProfile.user",
            "category",
            "convertedRentalItem"
    })
    List<RelocationSubmission> findAllByAssignedShopIdInOrderByCreatedAtDesc(List<UUID> shopIds);

    @EntityGraph(attributePaths = {
            "sellerUser",
            "assignedShop",
            "assignedShop.providerProfile",
            "assignedShop.providerProfile.user",
            "category",
            "convertedRentalItem"
    })
    List<RelocationSubmission> findAllByOrderByCreatedAtDesc();
}
