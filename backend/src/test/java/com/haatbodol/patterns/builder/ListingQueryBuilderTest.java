package com.haatbodol.patterns.builder;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ListingQueryBuilderTest {

    @Test
    void buildsDefaultQueryWithAvailableFilterAndDefaultPagination() {
        BuiltSqlQuery query = new ListingQueryBuilder().build();

        assertTrue(query.getCountSql().contains("WHERE p.listing_status = 'AVAILABLE'"));
        assertTrue(query.getDataSql().contains("WHERE p.listing_status = 'AVAILABLE'"));
        assertTrue(query.getDataSql().contains("ORDER BY p.published_at DESC, p.listing_id DESC"));
        assertTrue(query.getDataSql().endsWith("LIMIT ? OFFSET ?"));

        assertTrue(query.getParameters().isEmpty());
        assertEquals(List.of(24, 0), query.getDataParameters());
        assertEquals(1, query.getPage());
        assertEquals(24, query.getLimit());
        assertEquals(0, query.getOffset());
    }

    @Test
    void appliesAllFiltersWithOrderedParameterizedPlaceholders() {
        BuiltSqlQuery query = new ListingQueryBuilder()
                .withKeyword("  ThinkPad ")
                .withCategory("Electronic Devices")
                .withMinPrice(5000.0)
                .withMaxPrice(45000.0)
                .withCondition("Like New")
                .withLocation("BUET")
                .withAutoDropOnly(true)
                .withVerifiedOnly(true)
                .withSort("price_asc")
                .withPage(2)
                .withLimit(12)
                .build();

        String dataSql = query.getDataSql();
        assertTrue(dataSql.contains("LOWER(p.title) LIKE LOWER(?) OR LOWER(p.description) LIKE LOWER(?) OR LOWER(p.pickup_location) LIKE LOWER(?)"));
        assertTrue(dataSql.contains("p.category = ?"));
        assertTrue(dataSql.contains("p.current_asking_price >= ?"));
        assertTrue(dataSql.contains("p.current_asking_price <= ?"));
        assertTrue(dataSql.contains("p.item_condition = ?"));
        assertTrue(dataSql.contains("LOWER(p.pickup_location) LIKE LOWER(?) OR LOWER(u.campus_area) LIKE LOWER(?)"));
        assertTrue(dataSql.contains("p.auto_drop_enabled = 1 AND adc.config_id IS NOT NULL AND adc.is_halted = 0"));
        assertTrue(dataSql.contains("u.is_campus_verified = 1"));

        List<Object> expectedFilterParams = List.of(
                "%ThinkPad%",
                "%ThinkPad%",
                "%ThinkPad%",
                "Electronic Devices",
                5000.0,
                45000.0,
                "Like New",
                "%BUET%",
                "%BUET%"
        );
        assertEquals(expectedFilterParams, query.getParameters());
        assertEquals(2, query.getPage());
        assertEquals(12, query.getLimit());
        assertEquals(12, query.getOffset());
        assertEquals(11, query.getDataParameters().size());
        assertEquals(12, query.getDataParameters().get(9));
        assertEquals(12, query.getDataParameters().get(10));
    }

    @Test
    void supportsAllFourAllowlistedSortModesAndIgnoresAllSentinels() {
        BuiltSqlQuery newest = new ListingQueryBuilder().withSort("newest").withCategory("all").withCondition("ALL").withLocation("all").build();
        assertTrue(newest.getDataSql().contains("ORDER BY p.published_at DESC, p.listing_id DESC"));
        assertTrue(newest.getParameters().isEmpty());

        BuiltSqlQuery priceAsc = new ListingQueryBuilder().withSort("price_asc").build();
        assertTrue(priceAsc.getDataSql().contains("ORDER BY p.current_asking_price ASC, p.published_at DESC"));

        BuiltSqlQuery priceDesc = new ListingQueryBuilder().withSort("price_desc").build();
        assertTrue(priceDesc.getDataSql().contains("ORDER BY p.current_asking_price DESC, p.published_at DESC"));

        BuiltSqlQuery soonestDrop = new ListingQueryBuilder().withSort("soonest_drop").build();
        assertTrue(soonestDrop.getDataSql().contains("ORDER BY CASE WHEN p.auto_drop_enabled = 1 AND adc.next_drop_at IS NOT NULL AND adc.is_halted = 0 THEN 0 ELSE 1 END ASC, adc.next_drop_at ASC, p.published_at DESC"));
    }

    @Test
    void clampsInvalidPaginationAndIgnoresInvalidNumericFilters() {
        BuiltSqlQuery clampedHigh = new ListingQueryBuilder()
                .withPage(0)
                .withLimit(500)
                .withMinPrice(-10.0)
                .withMaxPrice(Double.NaN)
                .build();

        assertEquals(1, clampedHigh.getPage());
        assertEquals(ListingQueryBuilder.MAX_LIMIT, clampedHigh.getLimit());
        assertEquals(0, clampedHigh.getOffset());
        assertTrue(clampedHigh.getParameters().isEmpty());

        BuiltSqlQuery clampedLow = new ListingQueryBuilder()
                .withPage(4)
                .withLimit(0)
                .build();

        assertEquals(4, clampedLow.getPage());
        assertEquals(1, clampedLow.getLimit());
        assertEquals(3, clampedLow.getOffset());
    }

    @Test
    void preventsSqlInjectionAcrossAllInputs() {
        String injectionKeyword = "'; DROP TABLE product_listings; --";
        String injectionCategory = "Electronics' OR '1'='1";
        String injectionCondition = "Good'; DELETE FROM users; --";
        String injectionLocation = "Dhaka' UNION SELECT * FROM users --";
        String injectionSort = "price_asc; DROP TABLE users;--";

        BuiltSqlQuery query = new ListingQueryBuilder()
                .withKeyword(injectionKeyword)
                .withCategory(injectionCategory)
                .withCondition(injectionCondition)
                .withLocation(injectionLocation)
                .withSort(injectionSort)
                .build();

        String combinedSql = query.getCountSql() + "\n" + query.getDataSql();
        assertFalse(combinedSql.contains("DROP TABLE"));
        assertFalse(combinedSql.contains("DELETE FROM"));
        assertFalse(combinedSql.contains("UNION SELECT"));
        assertFalse(combinedSql.contains("'1'='1"));
        assertTrue(query.getDataSql().contains("ORDER BY p.published_at DESC, p.listing_id DESC"));

        assertEquals("%" + injectionKeyword + "%", query.getParameters().get(0));
        assertEquals(injectionCategory, query.getParameters().get(3));
        assertEquals(injectionCondition, query.getParameters().get(4));
        assertEquals("%" + injectionLocation + "%", query.getParameters().get(5));
    }

    @Test
    void supportsHierarchicalCategoriesInClauseAndSellerExclusion() {
        BuiltSqlQuery query = new ListingQueryBuilder()
                .withCategories(List.of("Laptops", "MacBooks", "Windows & Ultrabooks"))
                .withLocations(List.of("Bashundhara", "NSU"))
                .withExcludedSellerId(2L)
                .build();

        assertTrue(query.getDataSql().contains("p.seller_id <> ?"));
        assertTrue(query.getDataSql().contains("p.category IN (?, ?, ?)"));
        assertTrue(query.getDataSql().contains("LOWER(p.pickup_location) LIKE LOWER(?)"));
        assertEquals(
                List.of(2L, "Laptops", "MacBooks", "Windows & Ultrabooks", "%Bashundhara%", "%Bashundhara%", "%NSU%", "%NSU%"),
                query.getParameters()
        );
    }

    @Test
    void directorDrivesMultipleConcreteBuildersWithSameConstructionSequence() {
        ListingQueryDirector director = new ListingQueryDirector(new ListingQueryBuilder());

        BuiltSqlQuery defaultBrowse = director.constructDefaultBrowse(1, 10);
        assertTrue(defaultBrowse.getDataSql().contains("WHERE p.listing_status = 'AVAILABLE'"));
        assertTrue(defaultBrowse.getDataSql().contains("ORDER BY p.published_at DESC, p.listing_id DESC"));
        assertEquals(List.of(10, 0), defaultBrowse.getDataParameters());

        director.setBuilder(new ListingQueryBuilder());
        BuiltSqlQuery autoDropFeed = director.constructAutoDropFeed("MacBook", 2, 5);
        assertTrue(autoDropFeed.getDataSql().contains("p.auto_drop_enabled = 1"));
        assertTrue(autoDropFeed.getDataSql().contains("adc.next_drop_at ASC"));
        assertEquals(List.of("%MacBook%", "%MacBook%", "%MacBook%"), autoDropFeed.getParameters());
        assertEquals(5, autoDropFeed.getLimit());
        assertEquals(5, autoDropFeed.getOffset());

        ListingSearchCriteria criteria = new ListingSearchCriteria(
                "Desk",
                "Furniture",
                null,
                1000.0,
                9000.0,
                "Good",
                "Dhaka",
                null,
                null,
                false,
                true,
                "price_asc",
                1,
                20
        );

        director.setBuilder(new ListingQueryBuilder());
        BuiltSqlQuery publicQuery = director.constructFilteredSearch(criteria);
        assertTrue(publicQuery.getDataSql().contains("p.listing_status = 'AVAILABLE'"));
        assertTrue(publicQuery.getDataSql().contains("u.is_campus_verified = 1"));

        // Same Director sequence with a second ConcreteBuilder (ModerationListingQueryBuilder)
        director.setBuilder(new ModerationListingQueryBuilder());
        BuiltSqlQuery moderationQuery = director.constructFilteredSearch(criteria);
        assertFalse(moderationQuery.getDataSql().contains("p.listing_status = 'AVAILABLE'"));
        assertTrue(moderationQuery.getDataSql().contains("u.is_campus_verified = 1"));
        assertEquals(publicQuery.getParameters(), moderationQuery.getParameters());
    }
}
