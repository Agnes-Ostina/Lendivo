package lk.lendivo.pricing.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lk.lendivo.pricing.domain.ProviderPricingRule;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProviderPricingRuleRepository extends JpaRepository<ProviderPricingRule, UUID> {

    @EntityGraph(attributePaths = {"providerProfile", "providerProfile.user", "shop"})
    Optional<ProviderPricingRule> findWithDetailsById(UUID id);

    @EntityGraph(attributePaths = {"providerProfile", "providerProfile.user", "shop"})
    List<ProviderPricingRule> findAllByProviderProfileUserIdOrderByCreatedAtDesc(UUID userId);

    @EntityGraph(attributePaths = {"providerProfile", "providerProfile.user", "shop"})
    List<ProviderPricingRule> findAllByOrderByCreatedAtDesc();

    @EntityGraph(attributePaths = {"providerProfile", "shop"})
    List<ProviderPricingRule> findAllByProviderProfileIdAndActiveTrueOrderByUpdatedAtDesc(UUID providerProfileId);

    @EntityGraph(attributePaths = {"providerProfile", "shop"})
    List<ProviderPricingRule> findAllByShopIdAndActiveTrueOrderByUpdatedAtDesc(UUID shopId);
}
