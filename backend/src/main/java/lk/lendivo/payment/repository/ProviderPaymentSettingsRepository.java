package lk.lendivo.payment.repository;

import java.util.Optional;
import java.util.UUID;
import lk.lendivo.payment.domain.ProviderPaymentSettings;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProviderPaymentSettingsRepository extends JpaRepository<ProviderPaymentSettings, UUID> {

    @EntityGraph(attributePaths = {"providerProfile", "providerProfile.user", "updatedByUser"})
    Optional<ProviderPaymentSettings> findByProviderProfileId(UUID providerProfileId);
}
