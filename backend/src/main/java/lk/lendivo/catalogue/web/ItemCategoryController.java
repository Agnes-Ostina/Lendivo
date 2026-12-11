package lk.lendivo.catalogue.web;

import java.util.List;
import lk.lendivo.catalogue.service.ItemCategoryService;
import lk.lendivo.catalogue.web.dto.ItemCategoryResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/catalogue/categories")
public class ItemCategoryController {

    private final ItemCategoryService itemCategoryService;

    public ItemCategoryController(ItemCategoryService itemCategoryService) {
        this.itemCategoryService = itemCategoryService;
    }

    @GetMapping
    public ResponseEntity<List<ItemCategoryResponse>> listCategories() {
        return ResponseEntity.ok(itemCategoryService.listActiveCategories());
    }
}
