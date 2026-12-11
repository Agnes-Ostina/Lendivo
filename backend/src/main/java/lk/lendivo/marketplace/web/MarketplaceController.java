package lk.lendivo.marketplace.web;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import lk.lendivo.catalogue.service.ItemCategoryService;
import lk.lendivo.catalogue.web.dto.ItemCategoryResponse;
import lk.lendivo.marketplace.service.MarketplaceDiscoveryService;
import lk.lendivo.marketplace.web.dto.MarketplaceItemCardResponse;
import lk.lendivo.marketplace.web.dto.MarketplaceItemDetailResponse;
import lk.lendivo.marketplace.web.dto.MarketplacePageResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/marketplace")
public class MarketplaceController {

    private final MarketplaceDiscoveryService discoveryService;
    private final ItemCategoryService itemCategoryService;

    public MarketplaceController(
            MarketplaceDiscoveryService discoveryService,
            ItemCategoryService itemCategoryService
    ) {
        this.discoveryService = discoveryService;
        this.itemCategoryService = itemCategoryService;
    }

    @GetMapping("/categories")
    public ResponseEntity<List<ItemCategoryResponse>> listPublicCategories() {
        return ResponseEntity.ok(itemCategoryService.listActiveCategories());
    }

    @GetMapping("/items")
    public ResponseEntity<MarketplacePageResponse<MarketplaceItemCardResponse>> searchItems(
            @RequestParam(name = "q", required = false) String query,
            @RequestParam(name = "categoryId", required = false) Long categoryId,
            @RequestParam(name = "providerType", required = false) String providerType,
            @RequestParam(name = "location", required = false) String location,
            @RequestParam(name = "minPrice", required = false) BigDecimal minPrice,
            @RequestParam(name = "maxPrice", required = false) BigDecimal maxPrice,
            @RequestParam(name = "sort", required = false) String sort,
            @RequestParam(name = "page", required = false) Integer page,
            @RequestParam(name = "size", required = false) Integer size
    ) {
        return ResponseEntity.ok(discoveryService.searchItems(
                query,
                categoryId,
                providerType,
                location,
                minPrice,
                maxPrice,
                sort,
                page,
                size
        ));
    }

    @GetMapping("/items/{itemId}")
    public ResponseEntity<MarketplaceItemDetailResponse> getItemDetail(@PathVariable UUID itemId) {
        return ResponseEntity.ok(discoveryService.getPublicItemDetail(itemId));
    }
}
