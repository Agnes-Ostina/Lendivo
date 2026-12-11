package lk.lendivo.catalogue.repository;

import java.util.List;
import java.util.Optional;
import lk.lendivo.catalogue.domain.ItemCategory;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ItemCategoryRepository extends JpaRepository<ItemCategory, Long> {

    List<ItemCategory> findAllByActiveTrueOrderByNameAsc();

    Optional<ItemCategory> findByIdAndActiveTrue(Long id);
}
