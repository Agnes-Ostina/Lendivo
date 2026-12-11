package lk.lendivo.catalogue.service;

import java.util.List;
import lk.lendivo.catalogue.repository.ItemCategoryRepository;
import lk.lendivo.catalogue.web.dto.ItemCategoryResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ItemCategoryService {

    private final ItemCategoryRepository itemCategoryRepository;

    public ItemCategoryService(ItemCategoryRepository itemCategoryRepository) {
        this.itemCategoryRepository = itemCategoryRepository;
    }

    @Transactional(readOnly = true)
    public List<ItemCategoryResponse> listActiveCategories() {
        return itemCategoryRepository.findAllByActiveTrueOrderByNameAsc().stream()
                .map(ItemCategoryResponse::from)
                .toList();
    }
}
