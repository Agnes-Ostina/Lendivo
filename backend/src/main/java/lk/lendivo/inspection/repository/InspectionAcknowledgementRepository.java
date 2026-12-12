package lk.lendivo.inspection.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import lk.lendivo.inspection.domain.AcknowledgementParty;
import lk.lendivo.inspection.domain.InspectionAcknowledgement;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InspectionAcknowledgementRepository extends JpaRepository<InspectionAcknowledgement, UUID> {

    @EntityGraph(attributePaths = {"acknowledgedByUser"})
    List<InspectionAcknowledgement> findAllByInspectionIdOrderByAcknowledgedAtAsc(UUID inspectionId);

    @EntityGraph(attributePaths = {"acknowledgedByUser"})
    List<InspectionAcknowledgement> findAllByInspectionIdInOrderByInspectionIdAscAcknowledgedAtAsc(
            Collection<UUID> inspectionIds
    );

    boolean existsByInspectionIdAndParty(UUID inspectionId, AcknowledgementParty party);
}
