package lk.lendivo.shop.web;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lk.lendivo.identity.security.AuthenticatedUserPrincipal;
import lk.lendivo.identity.security.RoleAuthorization;
import lk.lendivo.shop.service.ShopLocationService;
import lk.lendivo.shop.service.ShopService;
import lk.lendivo.shop.web.dto.CreateShopLocationRequest;
import lk.lendivo.shop.web.dto.CreateShopRequest;
import lk.lendivo.shop.web.dto.ShopLocationResponse;
import lk.lendivo.shop.web.dto.ShopResponse;
import lk.lendivo.shop.web.dto.UpdateShopLocationRequest;
import lk.lendivo.shop.web.dto.UpdateShopRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/shops")
public class ShopController {

    private final ShopService shopService;
    private final ShopLocationService shopLocationService;

    public ShopController(ShopService shopService, ShopLocationService shopLocationService) {
        this.shopService = shopService;
        this.shopLocationService = shopLocationService;
    }

    @PostMapping
    @PreAuthorize(RoleAuthorization.HAS_SHOP_OWNER)
    public ResponseEntity<ShopResponse> createShop(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @Valid @RequestBody CreateShopRequest request
    ) {
        ShopResponse created = shopService.createShop(principal, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping
    @PreAuthorize(RoleAuthorization.HAS_SHOP_OWNER_OR_ADMIN)
    public ResponseEntity<List<ShopResponse>> listShops(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal
    ) {
        return ResponseEntity.ok(shopService.listShops(principal));
    }

    @GetMapping("/{shopId}")
    @PreAuthorize(RoleAuthorization.HAS_SHOP_OWNER_OR_ADMIN)
    public ResponseEntity<ShopResponse> getShop(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID shopId
    ) {
        return ResponseEntity.ok(shopService.getShop(principal, shopId));
    }

    @PutMapping("/{shopId}")
    @PreAuthorize(RoleAuthorization.HAS_SHOP_OWNER)
    public ResponseEntity<ShopResponse> updateShop(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID shopId,
            @Valid @RequestBody UpdateShopRequest request
    ) {
        return ResponseEntity.ok(shopService.updateShop(principal, shopId, request));
    }

    @PatchMapping("/{shopId}/deactivate")
    @PreAuthorize(RoleAuthorization.HAS_SHOP_OWNER_OR_ADMIN)
    public ResponseEntity<ShopResponse> deactivateShop(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID shopId
    ) {
        return ResponseEntity.ok(shopService.deactivateShop(principal, shopId));
    }

    @PostMapping("/{shopId}/locations")
    @PreAuthorize(RoleAuthorization.HAS_SHOP_OWNER)
    public ResponseEntity<ShopLocationResponse> addLocation(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID shopId,
            @Valid @RequestBody CreateShopLocationRequest request
    ) {
        ShopLocationResponse created = shopLocationService.addLocation(principal, shopId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/{shopId}/locations")
    @PreAuthorize(RoleAuthorization.HAS_SHOP_OWNER_OR_ADMIN)
    public ResponseEntity<List<ShopLocationResponse>> listLocations(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID shopId
    ) {
        return ResponseEntity.ok(shopLocationService.listLocations(principal, shopId));
    }

    @GetMapping("/{shopId}/locations/{locationId}")
    @PreAuthorize(RoleAuthorization.HAS_SHOP_OWNER_OR_ADMIN)
    public ResponseEntity<ShopLocationResponse> getLocation(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID shopId,
            @PathVariable UUID locationId
    ) {
        return ResponseEntity.ok(shopLocationService.getLocation(principal, shopId, locationId));
    }

    @PutMapping("/{shopId}/locations/{locationId}")
    @PreAuthorize(RoleAuthorization.HAS_SHOP_OWNER)
    public ResponseEntity<ShopLocationResponse> updateLocation(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID shopId,
            @PathVariable UUID locationId,
            @Valid @RequestBody UpdateShopLocationRequest request
    ) {
        return ResponseEntity.ok(shopLocationService.updateLocation(principal, shopId, locationId, request));
    }

    @PatchMapping("/{shopId}/locations/{locationId}/deactivate")
    @PreAuthorize(RoleAuthorization.HAS_SHOP_OWNER_OR_ADMIN)
    public ResponseEntity<ShopLocationResponse> deactivateLocation(
            @AuthenticationPrincipal AuthenticatedUserPrincipal principal,
            @PathVariable UUID shopId,
            @PathVariable UUID locationId
    ) {
        return ResponseEntity.ok(shopLocationService.deactivateLocation(principal, shopId, locationId));
    }
}
