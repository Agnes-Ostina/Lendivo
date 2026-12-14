package lk.lendivo.provider.repository;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lk.lendivo.provider.domain.ProviderProfile;
import lk.lendivo.provider.domain.ProviderType;
import lk.lendivo.provider.domain.VerificationStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProviderProfileRepository
        extends JpaRepository<ProviderProfile, UUID>, JpaSpecificationExecutor<ProviderProfile> {

    @Override
    @EntityGraph(attributePaths = {"user", "verifiedByUser"})
    Page<ProviderProfile> findAll(Specification<ProviderProfile> spec, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from ProviderProfile p where p.id = :id")
    Optional<ProviderProfile> findByIdForUpdate(@Param("id") UUID id);

    @EntityGraph(attributePaths = {"user", "verifiedByUser"})
    Optional<ProviderProfile> findWithUserById(UUID id);

    Optional<ProviderProfile> findByUserIdAndProviderType(UUID userId, ProviderType providerType);

    List<ProviderProfile> findAllByUserIdOrderByCreatedAtAsc(UUID userId);

    boolean existsByUserIdAndProviderType(UUID userId, ProviderType providerType);

    long countByVerificationStatus(VerificationStatus verificationStatus);
}
