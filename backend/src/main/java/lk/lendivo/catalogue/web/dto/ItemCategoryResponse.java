package lk.lendivo.catalogue.web.dto;

public record ItemCategoryResponse(
        Long id,
        String name,
        String description
) {
    public static ItemCategoryResponse from(lk.lendivo.catalogue.domain.ItemCategory category) {
        return new ItemCategoryResponse(category.getId(), category.getName(), category.getDescription());
    }
}
