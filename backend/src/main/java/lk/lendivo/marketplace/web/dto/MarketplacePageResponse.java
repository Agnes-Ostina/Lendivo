package lk.lendivo.marketplace.web.dto;

import java.util.List;

public record MarketplacePageResponse<T>(
        List<T> items,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean hasNext,
        boolean hasPrevious
) {
}
