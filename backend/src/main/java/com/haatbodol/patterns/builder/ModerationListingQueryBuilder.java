package com.haatbodol.patterns.builder;

import java.util.List;

/**
 * <h2>Pattern 6: Builder Pattern — {@code ModerationListingQueryBuilder}</h2>
 *
 * <p><strong>GoF Participant:</strong> {@code ConcreteBuilder} — builds parameterized
 * MySQL queries using the exact same {@link SqlQueryBuilder} construction steps as
 * {@link ListingQueryBuilder}, but produces an administrative/moderation representation
 * spanning non-public listing statuses ({@code AVAILABLE}, {@code RESERVED}, {@code HIDDEN},
 * {@code SOLD}) instead of restricting to {@code AVAILABLE}.</p>
 */
public class ModerationListingQueryBuilder implements SqlQueryBuilder {

    private final ListingSqlAssemblySupport assembly = new ListingSqlAssemblySupport();

    @Override
    public ModerationListingQueryBuilder withKeyword(String keyword) {
        assembly.setKeyword(keyword);
        return this;
    }

    @Override
    public ModerationListingQueryBuilder withCategory(String category) {
        assembly.setCategory(category);
        return this;
    }

    @Override
    public ModerationListingQueryBuilder withCategories(List<String> categories) {
        assembly.setCategories(categories);
        return this;
    }

    @Override
    public ModerationListingQueryBuilder withMinPrice(Double minPrice) {
        assembly.setMinPrice(minPrice);
        return this;
    }

    @Override
    public ModerationListingQueryBuilder withMaxPrice(Double maxPrice) {
        assembly.setMaxPrice(maxPrice);
        return this;
    }

    @Override
    public ModerationListingQueryBuilder withCondition(String condition) {
        assembly.setCondition(condition);
        return this;
    }

    @Override
    public ModerationListingQueryBuilder withLocation(String location) {
        assembly.setLocation(location);
        return this;
    }

    @Override
    public ModerationListingQueryBuilder withLocations(List<String> locations) {
        assembly.setLocations(locations);
        return this;
    }

    @Override
    public ModerationListingQueryBuilder withExcludedSellerId(Long excludedSellerId) {
        assembly.setExcludedSellerId(excludedSellerId);
        return this;
    }

    @Override
    public ModerationListingQueryBuilder withAutoDropOnly(Boolean autoDropOnly) {
        assembly.setAutoDropOnly(autoDropOnly);
        return this;
    }

    @Override
    public ModerationListingQueryBuilder withVerifiedOnly(Boolean verifiedOnly) {
        assembly.setVerifiedOnly(verifiedOnly);
        return this;
    }

    @Override
    public ModerationListingQueryBuilder withSort(String sort) {
        assembly.setSort(sort);
        return this;
    }

    @Override
    public ModerationListingQueryBuilder withPage(Integer page) {
        assembly.setPage(page);
        return this;
    }

    @Override
    public ModerationListingQueryBuilder withLimit(Integer limit) {
        assembly.setLimit(limit);
        return this;
    }

    @Override
    public BuiltSqlQuery build() {
        return assembly.assemble(null);
    }
}
