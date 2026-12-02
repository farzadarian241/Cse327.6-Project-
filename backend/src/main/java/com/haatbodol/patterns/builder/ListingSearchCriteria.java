package com.haatbodol.patterns.builder;

import java.util.List;

/**
 * Immutable search criteria passed to {@link ListingQueryDirector} to orchestrate
 * step-by-step {@link SqlQueryBuilder} construction.
 */
public record ListingSearchCriteria(
        String keyword,
        String category,
        List<String> categories,
        Double minPrice,
        Double maxPrice,
        String condition,
        String location,
        List<String> locations,
        Long excludedSellerId,
        Boolean autoDropOnly,
        Boolean verifiedOnly,
        String sort,
        Integer page,
        Integer limit
) {
}
