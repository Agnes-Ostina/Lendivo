package lk.lendivo.inspection.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import lk.lendivo.inspection.domain.InspectionEvidence;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InspectionEvidenceRepository extends JpaRepository<InspectionEvidence, UUID> {

    @EntityGraph(attributePaths = {"uploadedByUser"})
    List<InspectionEvidence> findAllByInspectionIdOrderByUploadedAtAsc(UUID inspectionId);

    @EntityGraph(attributePaths = {"uploadedByUser"})
    List<InspectionEvidence> findAllByInspectionIdInOrderByInspectionIdAscUploadedAtAsc(
            Collection<UUID> inspectionIds
    );

    long countByInspectionId(UUID inspectionId);
}
