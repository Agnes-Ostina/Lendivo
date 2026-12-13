package lk.lendivo.relocation.web.dto;

import java.util.UUID;
import lk.lendivo.shop.domain.Shop;

public record ParticipatingShopResponse(
        UUID shopId,
        String shopName,
        String description,
        String city,
        String district,
        String contactPhone
) {
    public static ParticipatingShopResponse from(Shop shop) {
        return new ParticipatingShopResponse(
                shop.getId(),
                shop.getName(),
                shop.getDescription(),
                shop.getProviderProfile().getCity(),
                shop.getProviderProfile().getDistrict(),
                shop.getContactPhone()
        );
    }
}
