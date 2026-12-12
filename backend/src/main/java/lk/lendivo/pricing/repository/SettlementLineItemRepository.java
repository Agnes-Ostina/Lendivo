package lk.lendivo.pricing.repository;

import java.util.List;
import java.util.UUID;
import lk.lendivo.pricing.domain.SettlementLineItem;
import lk.lendivo.pricing.domain.SettlementLineType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SettlementLineItemRepository extends JpaRepository<SettlementLineItem, UUID> {

    @EntityGraph(attributePaths = {"rentalItem", "inspection", "recordedByUser"})
    List<SettlementLineItem> findAllBySettlementIdOrderByRecordedAtAsc(UUID settlementId);

    List<SettlementLineItem> findAllBySettlementIdAndLineType(UUID settlementId, SettlementLineType lineType);
}
