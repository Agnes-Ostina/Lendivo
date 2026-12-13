package lk.lendivo.relocation.repository;

import java.util.List;
import java.util.UUID;
import lk.lendivo.relocation.domain.RelocationReviewDecision;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RelocationReviewDecisionRepository extends JpaRepository<RelocationReviewDecision, UUID> {

    @EntityGraph(attributePaths = {"shop", "decidedByUser"})
    List<RelocationReviewDecision> findAllBySubmissionIdOrderByDecidedAtDesc(UUID submissionId);
}
