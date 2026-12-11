package lk.lendivo.provider.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lk.lendivo.provider.domain.ProviderProfile;
import lk.lendivo.provider.domain.ProviderType;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProviderProfileRepository extends JpaRepository<ProviderProfile, UUID> {

    Optional<ProviderProfile> findByUserIdAndProviderType(UUID userId, ProviderType providerType);

    List<ProviderProfile> findAllByUserIdOrderByCreatedAtAsc(UUID userId);

    boolean existsByUserIdAndProviderType(UUID userId, ProviderType providerType);
}
