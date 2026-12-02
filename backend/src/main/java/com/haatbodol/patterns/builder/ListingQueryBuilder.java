package com.haatbodol.patterns.builder;

import java.util.List;

/**
 * <h2>Pattern 6: Builder Pattern — {@code ListingQueryBuilder}</h2>
 *
 * <p><strong>GoF Participant:</strong> {@code ConcreteBuilder} — constructs parameterized
 * MySQL {@code COUNT} and {@code SELECT} queries scoped to public {@code AVAILABLE}
 * marketplace listings.</p>
 */
public class ListingQueryBuilder implements SqlQueryBuilder {

    public static final int DEFAULT_PAGE = ListingSqlAssemblySupport.DEFAULT_PAGE;
    public static final int DEFAULT_LIMIT = ListingSqlAssemblySupport.DEFAULT_LIMIT;
    public static final int MAX_LIMIT = ListingSqlAssemblySupport.MAX_LIMIT;

    private final ListingSqlAssemblySupport assembly = new ListingSqlAssemblySupport();

    @Override
    public ListingQueryBuilder withKeyword(String keyword) {
        assembly.setKeyword(keyword);
        return this;
    }

    @Override
    public ListingQueryBuilder withCategory(String category) {
        assembly.setCategory(category);
        return this;
    }

    @Override
    public ListingQueryBuilder withCategories(List<String> categories) {
        assembly.setCategories(categories);
        return this;
    }

    @Override
    public ListingQueryBuilder withMinPrice(Double minPrice) {
        assembly.setMinPrice(minPrice);
        return this;
    }

    @Override
    public ListingQueryBuilder withMaxPrice(Double maxPrice) {
        assembly.setMaxPrice(maxPrice);
        return this;
    }

    @Override
    public ListingQueryBuilder withCondition(String condition) {
        assembly.setCondition(condition);
        return this;
    }

    @Override
    public ListingQueryBuilder withLocation(String location) {
        assembly.setLocation(location);
        return this;
    }

    @Override
    public ListingQueryBuilder withLocations(List<String> locations) {
        assembly.setLocations(locations);
        return this;
    }

    @Override
    public ListingQueryBuilder withExcludedSellerId(Long excludedSellerId) {
        assembly.setExcludedSellerId(excludedSellerId);
        return this;
    }

    @Override
    public ListingQueryBuilder withAutoDropOnly(Boolean autoDropOnly) {
        assembly.setAutoDropOnly(autoDropOnly);
        return this;
    }

    @Override
    public ListingQueryBuilder withVerifiedOnly(Boolean verifiedOnly) {
        assembly.setVerifiedOnly(verifiedOnly);
        return this;
    }

    @Override
    public ListingQueryBuilder withSort(String sort) {
        assembly.setSort(sort);
        return this;
    }

    @Override
    public ListingQueryBuilder withPage(Integer page) {
        assembly.setPage(page);
        return this;
    }

    @Override
    public ListingQueryBuilder withLimit(Integer limit) {
        assembly.setLimit(limit);
        return this;
    }

    @Override
    public BuiltSqlQuery build() {
        return assembly.assemble("p.listing_status = 'AVAILABLE'");
    }
}
