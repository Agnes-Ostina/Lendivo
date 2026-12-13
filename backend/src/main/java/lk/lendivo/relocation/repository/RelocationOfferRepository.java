package lk.lendivo.relocation.repository;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lk.lendivo.relocation.domain.RelocationOffer;
import lk.lendivo.relocation.domain.RelocationOfferStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RelocationOfferRepository extends JpaRepository<RelocationOffer, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM RelocationOffer o WHERE o.id = :id AND o.submission.id = :submissionId")
    Optional<RelocationOffer> findByIdAndSubmissionIdForUpdate(
            @Param("id") UUID id,
            @Param("submissionId") UUID submissionId
    );

    @EntityGraph(attributePaths = {"shop", "offeredByUser", "respondedByUser"})
    List<RelocationOffer> findAllBySubmissionIdOrderByCreatedAtDesc(UUID submissionId);

    List<RelocationOffer> findAllBySubmissionIdAndStatus(UUID submissionId, RelocationOfferStatus status);
}
