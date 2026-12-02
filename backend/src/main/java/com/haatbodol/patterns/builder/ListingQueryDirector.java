package com.haatbodol.patterns.builder;

import java.util.Objects;

/**
 * <h2>Pattern 6: Builder Pattern — {@code ListingQueryDirector}</h2>
 *
 * <p><strong>GoF Participant:</strong> {@code Director} — holds a {@link SqlQueryBuilder}
 * reference switchable via {@link #setBuilder(SqlQueryBuilder)} and executes standardized
 * construction sequences ({@link #constructFilteredSearch(ListingSearchCriteria)},
 * {@link #constructAutoDropFeed(String, Integer, Integer)},
 * {@link #constructDefaultBrowse(Integer, Integer)}) across any concrete builder
 * implementation.</p>
 */
public class ListingQueryDirector {

    private SqlQueryBuilder builder;

    public ListingQueryDirector() {
        this(new ListingQueryBuilder());
    }

    public ListingQueryDirector(SqlQueryBuilder builder) {
        setBuilder(builder);
    }

    /**
     * Switches the concrete {@link SqlQueryBuilder} used by this director.
     */
    public void setBuilder(SqlQueryBuilder builder) {
        this.builder = Objects.requireNonNull(builder, "SqlQueryBuilder must not be null");
    }

    public SqlQueryBuilder getBuilder() {
        return builder;
    }

    /**
     * Constructs a default marketplace browse query sorted newest-first.
     */
    public BuiltSqlQuery constructDefaultBrowse(Integer page, Integer limit) {
        return builder
                .withSort("newest")
                .withPage(page)
                .withLimit(limit)
                .build();
    }

    /**
     * Constructs a Dutch-auction Auto-Drop feed query sorted by soonest upcoming drop.
     */
    public BuiltSqlQuery constructAutoDropFeed(String keyword, Integer page, Integer limit) {
        return builder
                .withKeyword(keyword)
                .withAutoDropOnly(true)
                .withSort("soonest_drop")
                .withPage(page)
                .withLimit(limit)
                .build();
    }

    /**
     * Executes the complete marketplace search construction sequence in deterministic order.
     */
    public BuiltSqlQuery constructFilteredSearch(ListingSearchCriteria criteria) {
        if (criteria == null) {
            return constructDefaultBrowse(null, null);
        }

        builder
                .withKeyword(criteria.keyword())
                .withExcludedSellerId(criteria.excludedSellerId())
                .withMinPrice(criteria.minPrice())
                .withMaxPrice(criteria.maxPrice())
                .withCondition(criteria.condition())
                .withAutoDropOnly(criteria.autoDropOnly())
                .withVerifiedOnly(criteria.verifiedOnly())
                .withSort(criteria.sort())
                .withPage(criteria.page())
                .withLimit(criteria.limit());

        if (criteria.categories() != null && !criteria.categories().isEmpty()) {
            builder.withCategories(criteria.categories());
        } else {
            builder.withCategory(criteria.category());
        }

        if (criteria.locations() != null && !criteria.locations().isEmpty()) {
            builder.withLocations(criteria.locations());
        } else {
            builder.withLocation(criteria.location());
        }

        return builder.build();
    }
}
