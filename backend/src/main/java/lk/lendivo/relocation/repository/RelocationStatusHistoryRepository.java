package lk.lendivo.relocation.repository;

import java.util.List;
import java.util.UUID;
import lk.lendivo.relocation.domain.RelocationStatusHistory;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RelocationStatusHistoryRepository extends JpaRepository<RelocationStatusHistory, UUID> {

    @EntityGraph(attributePaths = {"changedByUser"})
    List<RelocationStatusHistory> findAllBySubmissionIdOrderByChangedAtAsc(UUID submissionId);
}
