package lk.lendivo.relocation.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lk.lendivo.relocation.domain.RelocationSubmissionImage;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RelocationSubmissionImageRepository extends JpaRepository<RelocationSubmissionImage, UUID> {

    long countBySubmissionId(UUID submissionId);

    List<RelocationSubmissionImage> findAllBySubmissionIdOrderBySortOrderAscUploadedAtAsc(UUID submissionId);

    List<RelocationSubmissionImage> findAllBySubmissionIdInOrderBySubmissionIdAscSortOrderAscUploadedAtAsc(
            List<UUID> submissionIds
    );

    Optional<RelocationSubmissionImage> findByIdAndSubmissionId(UUID id, UUID submissionId);
}
