package com.haatbodol.patterns.builder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Shared parameterized SQL predicate, sorting allowlist, and pagination assembly
 * helper used by concrete {@link SqlQueryBuilder} implementations to avoid duplicating
 * filter binding logic.
 */
final class ListingSqlAssemblySupport {

    static final int DEFAULT_PAGE = 1;
    static final int DEFAULT_LIMIT = 24;
    static final int MAX_LIMIT = 100;

    static final String SELECT_COLUMNS = """
            SELECT
                p.listing_id,
                p.seller_id,
                p.title,
                p.description,
                p.category,
                CAST(p.original_price AS DOUBLE) AS original_price,
                p.age_in_months,
                p.item_condition,
                CAST(p.suggested_min_price AS DOUBLE) AS suggested_min_price,
                CAST(p.suggested_max_price AS DOUBLE) AS suggested_max_price,
                CAST(p.current_asking_price AS DOUBLE) AS current_asking_price,
                p.pickup_location,
                p.listing_status,
                p.is_negotiable,
                p.auto_drop_enabled,
                p.published_at,
                p.updated_at,
                u.full_name AS seller_name,
                CAST(u.average_rating AS DOUBLE) AS seller_rating,
                u.total_reviews AS seller_reviews,
                u.campus_area AS seller_campus_area,
                u.is_campus_verified,
                img.image_url,
                CAST(adc.min_reserve_price AS DOUBLE) AS min_reserve_price,
                CAST(adc.drop_percentage AS DOUBLE) AS drop_percentage,
                adc.next_drop_at,
                adc.is_halted
            FROM product_listings p
            INNER JOIN users u ON p.seller_id = u.user_id
            LEFT JOIN listing_images img ON p.listing_id = img.listing_id AND img.display_order = 1
            LEFT JOIN auto_drop_configs adc ON p.listing_id = adc.listing_id AND adc.is_halted = 0
            """;

    static final String COUNT_FROM_CLAUSE = """
            SELECT COUNT(*) AS total
            FROM product_listings p
            INNER JOIN users u ON p.seller_id = u.user_id
            LEFT JOIN auto_drop_configs adc ON p.listing_id = adc.listing_id AND adc.is_halted = 0
            """;

    private String keyword;
    private String category;
    private List<String> categories;
    private Double minPrice;
    private Double maxPrice;
    private String condition;
    private String location;
    private List<String> locations;
    private Long excludedSellerId;
    private Boolean autoDropOnly;
    private Boolean verifiedOnly;
    private String sort = "newest";
    private int page = DEFAULT_PAGE;
    private int limit = DEFAULT_LIMIT;

    void setKeyword(String keyword) {
        this.keyword = normalizeFilterText(keyword);
    }

    void setCategory(String category) {
        String clean = normalizeFilterText(category);
        if (clean != null && !"all".equalsIgnoreCase(clean)) {
            this.category = clean;
            this.categories = null;
        } else {
            this.category = null;
            this.categories = null;
        }
    }

    void setCategories(List<String> categories) {
        List<String> cleaned = cleanList(categories);
        this.categories = cleaned;
        if (this.categories != null) {
            this.category = null;
        }
    }

    void setMinPrice(Double minPrice) {
        if (minPrice != null && !minPrice.isNaN() && !minPrice.isInfinite() && minPrice >= 0.0) {
            this.minPrice = minPrice;
        } else {
            this.minPrice = null;
        }
    }

    void setMaxPrice(Double maxPrice) {
        if (maxPrice != null && !maxPrice.isNaN() && !maxPrice.isInfinite() && maxPrice >= 0.0) {
            this.maxPrice = maxPrice;
        } else {
            this.maxPrice = null;
        }
    }

    void setCondition(String condition) {
        String clean = normalizeFilterText(condition);
        this.condition = (clean != null && !"all".equalsIgnoreCase(clean)) ? clean : null;
    }

    void setLocation(String location) {
        String clean = normalizeFilterText(location);
        if (clean != null && !"all".equalsIgnoreCase(clean)) {
            this.location = clean;
            this.locations = null;
        } else {
            this.location = null;
            this.locations = null;
        }
    }

    void setLocations(List<String> locations) {
        List<String> cleaned = cleanList(locations);
        this.locations = cleaned;
        if (this.locations != null) {
            this.location = null;
        }
    }

    void setExcludedSellerId(Long excludedSellerId) {
        this.excludedSellerId = (excludedSellerId != null && excludedSellerId > 0L) ? excludedSellerId : null;
    }

    void setAutoDropOnly(Boolean autoDropOnly) {
        this.autoDropOnly = Boolean.TRUE.equals(autoDropOnly);
    }

    void setVerifiedOnly(Boolean verifiedOnly) {
        this.verifiedOnly = Boolean.TRUE.equals(verifiedOnly);
    }

    void setSort(String sort) {
        String clean = normalizeFilterText(sort);
        this.sort = clean != null ? clean.toLowerCase(Locale.ROOT) : "newest";
    }

    void setPage(Integer page) {
        this.page = (page != null && page >= 1) ? page : DEFAULT_PAGE;
    }

    void setLimit(Integer limit) {
        this.limit = (limit != null) ? Math.max(1, Math.min(MAX_LIMIT, limit)) : DEFAULT_LIMIT;
    }

    BuiltSqlQuery assemble(String baseStatusPredicate) {
        List<String> predicates = new ArrayList<>();
        List<Object> params = new ArrayList<>();

        if (baseStatusPredicate != null && !baseStatusPredicate.isBlank()) {
            predicates.add(baseStatusPredicate);
        }

        if (excludedSellerId != null) {
            predicates.add("p.seller_id <> ?");
            params.add(excludedSellerId);
        }

        if (keyword != null) {
            String likePattern = "%" + keyword + "%";
            predicates.add("(LOWER(p.title) LIKE LOWER(?) OR LOWER(p.description) LIKE LOWER(?) OR LOWER(p.pickup_location) LIKE LOWER(?))");
            params.add(likePattern);
            params.add(likePattern);
            params.add(likePattern);
        }

        if (categories != null && !categories.isEmpty()) {
            String placeholders = String.join(", ", Collections.nCopies(categories.size(), "?"));
            predicates.add("p.category IN (" + placeholders + ")");
            params.addAll(categories);
        } else if (category != null) {
            predicates.add("p.category = ?");
            params.add(category);
        }

        if (minPrice != null) {
            predicates.add("p.current_asking_price >= ?");
            params.add(minPrice);
        }

        if (maxPrice != null) {
            predicates.add("p.current_asking_price <= ?");
            params.add(maxPrice);
        }

        if (condition != null) {
            predicates.add("p.item_condition = ?");
            params.add(condition);
        }

        if (locations != null && !locations.isEmpty()) {
            List<String> locationBranches = new ArrayList<>(locations.size());
            for (String loc : locations) {
                String pattern = "%" + loc + "%";
                locationBranches.add("(LOWER(p.pickup_location) LIKE LOWER(?) OR LOWER(u.campus_area) LIKE LOWER(?))");
                params.add(pattern);
                params.add(pattern);
            }
            predicates.add("(" + String.join(" OR ", locationBranches) + ")");
        } else if (location != null) {
            String locationPattern = "%" + location + "%";
            predicates.add("(LOWER(p.pickup_location) LIKE LOWER(?) OR LOWER(u.campus_area) LIKE LOWER(?))");
            params.add(locationPattern);
            params.add(locationPattern);
        }

        if (Boolean.TRUE.equals(autoDropOnly)) {
            predicates.add("p.auto_drop_enabled = 1 AND adc.config_id IS NOT NULL AND adc.is_halted = 0");
        }

        if (Boolean.TRUE.equals(verifiedOnly)) {
            predicates.add("u.is_campus_verified = 1");
        }

        String whereClause = predicates.isEmpty() ? "" : ("WHERE " + String.join(" AND ", predicates));
        String orderByClause = resolveOrderByClause(sort);

        int safePage = Math.max(1, page);
        int safeLimit = Math.max(1, Math.min(MAX_LIMIT, limit));
        int offset = (safePage - 1) * safeLimit;

        String countSql = COUNT_FROM_CLAUSE + whereClause;
        String dataSql = SELECT_COLUMNS + (whereClause.isEmpty() ? "" : (whereClause + " "))
                + orderByClause + " LIMIT ? OFFSET ?";

        return new BuiltSqlQuery(countSql, dataSql, params, safePage, safeLimit, offset);
    }

    private static String resolveOrderByClause(String sortKey) {
        if (sortKey == null) {
            return "ORDER BY p.published_at DESC, p.listing_id DESC";
        }
        return switch (sortKey) {
            case "price_asc" -> "ORDER BY p.current_asking_price ASC, p.published_at DESC";
            case "price_desc" -> "ORDER BY p.current_asking_price DESC, p.published_at DESC";
            case "soonest_drop" -> "ORDER BY CASE WHEN p.auto_drop_enabled = 1 AND adc.next_drop_at IS NOT NULL AND adc.is_halted = 0 THEN 0 ELSE 1 END ASC, adc.next_drop_at ASC, p.published_at DESC";
            default -> "ORDER BY p.published_at DESC, p.listing_id DESC";
        };
    }

    private static List<String> cleanList(List<String> raw) {
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        List<String> cleaned = new ArrayList<>();
        for (String item : raw) {
            String clean = normalizeFilterText(item);
            if (clean != null && !"all".equalsIgnoreCase(clean)) {
                cleaned.add(clean);
            }
        }
        return cleaned.isEmpty() ? null : cleaned;
    }

    private static String normalizeFilterText(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
