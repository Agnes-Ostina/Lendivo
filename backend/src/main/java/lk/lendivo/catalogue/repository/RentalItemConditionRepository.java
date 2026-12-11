package lk.lendivo.catalogue.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lk.lendivo.catalogue.domain.ConditionRecordType;
import lk.lendivo.catalogue.domain.RentalItemCondition;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RentalItemConditionRepository extends JpaRepository<RentalItemCondition, UUID> {

    Optional<RentalItemCondition> findByRentalItemIdAndRecordType(UUID rentalItemId, ConditionRecordType recordType);

    List<RentalItemCondition> findAllByRentalItemIdInAndRecordType(
            Collection<UUID> rentalItemIds,
            ConditionRecordType recordType
    );
}
