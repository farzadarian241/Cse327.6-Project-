package com.haatbodol.patterns.composite;

import com.haatbodol.patterns.singleton.DatabasePool;
import org.springframework.stereotype.Service;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * <h2>Pattern 9B: Composite Pattern (Catalog Hierarchy) — {@code CatalogHierarchyService}</h2>
 *
 * <p>Builds live {@link CategoryNode} trees from the MySQL {@code categories} table and
 * aggregates available listing counts recursively via {@link CompositeCategory} and
 * {@link LeafCategory}. Also builds a hierarchical Campus Location Composite tree for
 * Dhaka university zones and resolves leaf sub-categories back to top-level Strategy roots.</p>
 */
@Service
public class CatalogHierarchyService {

    public static final String ROOT_ELECTRONICS = "Electronic Devices";
    public static final String ROOT_FURNITURE = "Furniture";
    public static final String ROOT_CLOTHING = "Clothing";

    private record CategoryRow(long categoryId, Long parentId, String name, String slug, String description) {
    }

    /**
     * Loads the full category Composite tree from MySQL {@code categories} and populates
     * recursive {@code AVAILABLE} listing counts (excluding {@code excludedSellerId} when provided).
     */
    public CompositeCategory getCategoryTree(Long excludedSellerId) {
        try (Connection conn = DatabasePool.getInstance().getConnection()) {
            List<CategoryRow> rows = fetchCategoryRows(conn);
            Map<String, Integer> countsByCategory = fetchAvailableCategoryCounts(conn, excludedSellerId);

            if (rows.isEmpty()) {
                CompositeCategory fallback = buildDefaultCategoryTree();
                applyCountsRecursively(fallback, countsByCategory);
                return fallback;
            }
            return buildTreeFromRows(rows, countsByCategory);
        } catch (Exception ex) {
            return buildDefaultCategoryTree();
        }
    }

    /**
     * Loads the campus-area Composite tree and populates recursive {@code AVAILABLE} listing counts
     * by matching each leaf campus keyword against {@code pickup_location} and {@code campus_area}.
     */
    public CompositeCategory getLocationTree(Long excludedSellerId) {
        CompositeCategory root = buildDefaultLocationTree();
        try (Connection conn = DatabasePool.getInstance().getConnection()) {
            List<String[]> activeLocations = fetchAvailableLocations(conn, excludedSellerId);
            assignLocationCounts(root, activeLocations);
        } catch (Exception ignored) {
            // Return structural location tree with zero counts if DB unavailable
        }
        return root;
    }

    /**
     * Expands a selected category (parent, mid-tier, or leaf) into all descendant category names
     * for {@code WHERE p.category IN (...)}. Returns a single-element list when unknown so caller
     * SQL still executes cleanly with zero matches.
     */
    public List<String> expandCategoryFilter(String categoryName) {
        if (categoryName == null || categoryName.isBlank() || "all".equalsIgnoreCase(categoryName.trim())) {
            return List.of();
        }
        String trimmed = categoryName.trim();
        CompositeCategory tree = getCategoryTree(null);
        CategoryNode match = tree.findByName(trimmed);
        if (match != null) {
            return match.getDescendantNames();
        }
        return List.of(trimmed);
    }

    /**
     * Expands a campus zone or area into all descendant campus search keywords.
     */
    public List<String> expandLocationFilter(String locationName) {
        if (locationName == null || locationName.isBlank() || "all".equalsIgnoreCase(locationName.trim())) {
            return List.of();
        }
        String trimmed = locationName.trim();
        CompositeCategory tree = buildDefaultLocationTree();
        CategoryNode match = tree.findByName(trimmed);
        if (match != null) {
            return match.getDescendantNames();
        }
        return List.of(trimmed);
    }

    /**
     * Resolves any category or leaf sub-category name back to one of the 3 top-level
     * Depreciation Strategy categories ({@code Electronic Devices}, {@code Furniture}, {@code Clothing}),
     * or {@code null} if the name is not part of the catalog.
     */
    public String resolveStrategyRootCategory(String categoryName) {
        if (categoryName == null || categoryName.isBlank()) {
            return null;
        }
        String trimmed = categoryName.trim();
        CompositeCategory root = getCategoryTree(null);
        for (CategoryNode topBranch : root.getChildren()) {
            if (topBranch.findByName(trimmed) != null) {
                return topBranch.getName();
            }
        }
        return null;
    }

    /**
     * Normalizes a category input against the live hierarchy (preserving exact canonical casing).
     */
    public String resolveCanonicalCategoryName(String categoryName) {
        if (categoryName == null || categoryName.isBlank()) {
            return null;
        }
        CompositeCategory root = getCategoryTree(null);
        CategoryNode match = root.findByName(categoryName.trim());
        if (match == null || "ROOT".equalsIgnoreCase(match.getNodeType())) {
            return null;
        }
        return match.getName();
    }

    /**
     * Flattens all selectable leaf (and mid-tier) sub-categories paired with their top-level Strategy root
     * for listing creation dropdowns.
     */
    public List<Map<String, Object>> listSelectableCategories(CompositeCategory root) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (CategoryNode topBranch : root.getChildren()) {
            String rootName = topBranch.getName();
            collectLeavesWithPath(topBranch, rootName, rootName, result);
        }
        return result;
    }

    private void collectLeavesWithPath(
            CategoryNode node,
            String rootName,
            String pathPrefix,
            List<Map<String, Object>> out
    ) {
        if (node instanceof CompositeCategory comp && !comp.getChildren().isEmpty()) {
            for (CategoryNode child : comp.getChildren()) {
                collectLeavesWithPath(child, rootName, pathPrefix + " > " + child.getName(), out);
            }
            return;
        }
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("name", node.getName());
        item.put("slug", node.getSlug());
        item.put("root_category", rootName);
        item.put("path", pathPrefix);
        item.put("listing_count", node.getListingCount());
        out.add(item);
    }

    /**
     * Pure in-memory default tree mirroring the seeded 3-level MySQL {@code categories} hierarchy.
     */
    public static CompositeCategory buildDefaultCategoryTree() {
        CompositeCategory root = new CompositeCategory(0L, "All Categories", "all-categories", "All campus categories", "ROOT", 0);

        // 1. Electronic Devices -> Sub-groups -> Leaves
        CompositeCategory electronics = new CompositeCategory(1L, ROOT_ELECTRONICS, "electronic-devices",
                "Laptops, smartphones, tablets, monitors, and accessories", "COMPOSITE", 0);

        CompositeCategory laptops = new CompositeCategory(4L, "Laptops", "laptops",
                "Apple MacBooks and Windows ultrabooks", "COMPOSITE", 0);
        laptops.add(new LeafCategory(7L, "MacBooks", "macbooks", "Apple Silicon & Intel MacBooks", 0));
        laptops.add(new LeafCategory(8L, "Windows & Ultrabooks", "windows-ultrabooks", "Dell XPS, ThinkPad, Asus ZenBook", 0));

        CompositeCategory mobileTablets = new CompositeCategory(5L, "Mobile & Tablets", "mobile-tablets",
                "Smartphones and student note-taking tablets", "COMPOSITE", 0);
        mobileTablets.add(new LeafCategory(9L, "Smartphones", "smartphones", "Android & iOS phones", 0));
        mobileTablets.add(new LeafCategory(10L, "Tablets & E-Readers", "tablets-ereaders", "iPads, Galaxy Tabs, Kindles", 0));

        CompositeCategory peripherals = new CompositeCategory(6L, "Monitors & Peripherals", "monitors-peripherals",
                "4K displays, ANC headphones, mice, and keyboards", "COMPOSITE", 0);
        peripherals.add(new LeafCategory(11L, "Monitors & Displays", "monitors-displays", "External monitors & stands", 0));
        peripherals.add(new LeafCategory(12L, "Headphones & Audio", "headphones-audio", "Wireless ANC headphones & speakers", 0));
        peripherals.add(new LeafCategory(13L, "Mice & Keyboards", "mice-keyboards", "Mechanical keyboards & ergonomic mice", 0));

        electronics.add(laptops);
        electronics.add(mobileTablets);
        electronics.add(peripherals);

        // 2. Furniture -> Sub-groups -> Leaves
        CompositeCategory furniture = new CompositeCategory(2L, ROOT_FURNITURE, "furniture",
                "Study desks, ergonomic chairs, bookshelves, and dorm storage", "COMPOSITE", 0);

        CompositeCategory desksTables = new CompositeCategory(14L, "Desks & Tables", "desks-tables",
                "Full study desks and bedside laptop tables", "COMPOSITE", 0);
        desksTables.add(new LeafCategory(16L, "Study Desks", "study-desks", "Solid wood and student study desks", 0));
        desksTables.add(new LeafCategory(17L, "Laptop & Bedside Tables", "laptop-bedside-tables", "Adjustable and compact bed desks", 0));

        CompositeCategory seatingStorage = new CompositeCategory(15L, "Seating & Storage", "seating-storage",
                "Chairs, bookshelves, and dorm wardrobes", "COMPOSITE", 0);
        seatingStorage.add(new LeafCategory(18L, "Ergonomic Chairs", "ergonomic-chairs", "Mesh office and study chairs", 0));
        seatingStorage.add(new LeafCategory(19L, "Bookshelves & Storage", "bookshelves-storage", "Bookshelves and dorm wardrobes", 0));

        furniture.add(desksTables);
        furniture.add(seatingStorage);

        // 3. Clothing -> Sub-groups -> Leaves
        CompositeCategory clothing = new CompositeCategory(3L, ROOT_CLOTHING, "clothing",
                "Outerwear, footwear, traditional wear, and casual apparel", "COMPOSITE", 0);

        CompositeCategory outerwear = new CompositeCategory(20L, "Outerwear & Hoodies", "outerwear-hoodies",
                "Winter down jackets and campus fleece hoodies", "COMPOSITE", 0);
        outerwear.add(new LeafCategory(22L, "Winter Jackets", "winter-jackets", "Down and windproof winter jackets", 0));
        outerwear.add(new LeafCategory(23L, "Hoodies & Sweatshirts", "hoodies-sweatshirts", "University zip hoodies & pullovers", 0));

        CompositeCategory apparelFootwear = new CompositeCategory(21L, "Footwear & Everyday Wear", "footwear-everyday-wear",
                "Sneakers, traditional sets, and denim", "COMPOSITE", 0);
        apparelFootwear.add(new LeafCategory(24L, "Sneakers & Footwear", "sneakers-footwear", "Running and casual campus sneakers", 0));
        apparelFootwear.add(new LeafCategory(25L, "Traditional & Formal", "traditional-formal", "Silk kurtas and formal wear", 0));
        apparelFootwear.add(new LeafCategory(26L, "Casual & Denim", "casual-denim", "Jeans and everyday shirts", 0));

        clothing.add(outerwear);
        clothing.add(apparelFootwear);

        root.add(electronics);
        root.add(furniture);
        root.add(clothing);
        return root;
    }

    /**
     * Builds the Composite tree of Dhaka campus locations & pickup hubs.
     */
    public static CompositeCategory buildDefaultLocationTree() {
        CompositeCategory root = new CompositeCategory(null, "All Campus Areas", "all-campuses", "All Dhaka pickup zones", "ROOT", 0);

        CompositeCategory bashundhara = new CompositeCategory("Bashundhara Zone", "bashundhara-zone");
        bashundhara.add(new LeafCategory("Bashundhara", "bashundhara"));
        bashundhara.add(new LeafCategory("NSU", "nsu"));

        CompositeCategory baddaMohakhali = new CompositeCategory("Mohakhali & Badda", "mohakhali-badda");
        baddaMohakhali.add(new LeafCategory("Mohakhali", "mohakhali"));
        baddaMohakhali.add(new LeafCategory("BRACU", "bracu"));

        CompositeCategory dhanmondi = new CompositeCategory("Dhanmondi Zone", "dhanmondi-zone");
        dhanmondi.add(new LeafCategory("Dhanmondi", "dhanmondi"));

        CompositeCategory duZone = new CompositeCategory("DU & Shahbagh", "du-shahbagh");
        duZone.add(new LeafCategory("Dhaka University", "dhaka-university"));
        duZone.add(new LeafCategory("Nilkhet", "nilkhet"));

        CompositeCategory northWest = new CompositeCategory("Uttara & Mirpur", "uttara-mirpur");
        northWest.add(new LeafCategory("Uttara", "uttara"));
        northWest.add(new LeafCategory("Mirpur", "mirpur"));

        root.add(bashundhara);
        root.add(baddaMohakhali);
        root.add(dhanmondi);
        root.add(duZone);
        root.add(northWest);
        return root;
    }

    private CompositeCategory buildTreeFromRows(List<CategoryRow> rows, Map<String, Integer> countsByCategory) {
        Map<Long, List<CategoryRow>> childrenByParent = new LinkedHashMap<>();
        List<CategoryRow> topLevel = new ArrayList<>();

        for (CategoryRow row : rows) {
            if (row.parentId() == null) {
                topLevel.add(row);
            } else {
                childrenByParent.computeIfAbsent(row.parentId(), ignored -> new ArrayList<>()).add(row);
            }
        }

        CompositeCategory root = new CompositeCategory(0L, "All Categories", "all-categories", "All campus categories", "ROOT", 0);
        for (CategoryRow top : topLevel) {
            root.add(buildNodeRecursive(top, childrenByParent, countsByCategory));
        }
        return root;
    }

    private CategoryNode buildNodeRecursive(
            CategoryRow row,
            Map<Long, List<CategoryRow>> childrenByParent,
            Map<String, Integer> countsByCategory
    ) {
        List<CategoryRow> childRows = childrenByParent.get(row.categoryId());
        int directCount = countsByCategory.getOrDefault(row.name().toLowerCase(Locale.ROOT), 0);

        if (childRows == null || childRows.isEmpty()) {
            return new LeafCategory(row.categoryId(), row.name(), row.slug(), row.description(), directCount);
        }

        CompositeCategory composite = new CompositeCategory(
                row.categoryId(),
                row.name(),
                row.slug(),
                row.description(),
                "COMPOSITE",
                directCount
        );
        for (CategoryRow childRow : childRows) {
            composite.add(buildNodeRecursive(childRow, childrenByParent, countsByCategory));
        }
        return composite;
    }

    private static void applyCountsRecursively(CategoryNode node, Map<String, Integer> countsByCategory) {
        int count = countsByCategory.getOrDefault(node.getName().toLowerCase(Locale.ROOT), 0);
        if (node instanceof LeafCategory leaf) {
            leaf.setListingCount(count);
        } else if (node instanceof CompositeCategory comp) {
            comp.setDirectListingCount(count);
            for (CategoryNode child : comp.getChildren()) {
                applyCountsRecursively(child, countsByCategory);
            }
        }
    }

    private static List<CategoryRow> fetchCategoryRows(Connection conn) throws SQLException {
        List<CategoryRow> rows = new ArrayList<>();
        String sql = "SELECT category_id, parent_id, name, slug, description FROM categories ORDER BY category_id ASC";
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Object parentObj = rs.getObject("parent_id");
                Long parentId = parentObj instanceof Number num ? num.longValue() : null;
                rows.add(new CategoryRow(
                        rs.getLong("category_id"),
                        parentId,
                        rs.getString("name"),
                        rs.getString("slug"),
                        rs.getString("description")
                ));
            }
        } catch (SQLException ex) {
            // If categories table hasn't been created yet, gracefully return empty to use default tree
            return List.of();
        }
        return rows;
    }

    private static Map<String, Integer> fetchAvailableCategoryCounts(
            Connection conn,
            Long excludedSellerId
    ) throws SQLException {
        Map<String, Integer> counts = new LinkedHashMap<>();
        String sql = excludedSellerId != null && excludedSellerId > 0L
                ? "SELECT category, COUNT(*) AS cnt FROM product_listings WHERE listing_status = 'AVAILABLE' AND seller_id <> ? GROUP BY category"
                : "SELECT category, COUNT(*) AS cnt FROM product_listings WHERE listing_status = 'AVAILABLE' GROUP BY category";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            if (excludedSellerId != null && excludedSellerId > 0L) {
                ps.setLong(1, excludedSellerId);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String cat = rs.getString("category");
                    if (cat != null) {
                        counts.put(cat.trim().toLowerCase(Locale.ROOT), rs.getInt("cnt"));
                    }
                }
            }
        }
        return counts;
    }

    private static List<String[]> fetchAvailableLocations(
            Connection conn,
            Long excludedSellerId
    ) throws SQLException {
        List<String[]> locs = new ArrayList<>();
        String sql = excludedSellerId != null && excludedSellerId > 0L
                ? "SELECT p.pickup_location, u.campus_area FROM product_listings p INNER JOIN users u ON p.seller_id = u.user_id WHERE p.listing_status = 'AVAILABLE' AND p.seller_id <> ?"
                : "SELECT p.pickup_location, u.campus_area FROM product_listings p INNER JOIN users u ON p.seller_id = u.user_id WHERE p.listing_status = 'AVAILABLE'";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            if (excludedSellerId != null && excludedSellerId > 0L) {
                ps.setLong(1, excludedSellerId);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String pickup = rs.getString("pickup_location");
                    String area = rs.getString("campus_area");
                    locs.add(new String[]{
                            pickup != null ? pickup.toLowerCase(Locale.ROOT) : "",
                            area != null ? area.toLowerCase(Locale.ROOT) : ""
                    });
                }
            }
        }
        return locs;
    }

    private static void assignLocationCounts(CompositeCategory root, List<String[]> activeLocations) {
        for (String[] pair : activeLocations) {
            String combined = pair[0] + " " + pair[1];
            assignFirstMatchingLeaf(root, combined);
        }
    }

    private static boolean assignFirstMatchingLeaf(CategoryNode node, String combinedText) {
        if (node instanceof LeafCategory leaf) {
            String key = leaf.getName().toLowerCase(Locale.ROOT);
            if (combinedText.contains(key)) {
                leaf.addListingCount(1);
                return true;
            }
            return false;
        }
        if (node instanceof CompositeCategory comp) {
            for (CategoryNode child : comp.getChildren()) {
                if (assignFirstMatchingLeaf(child, combinedText)) {
                    return true;
                }
            }
        }
        return false;
    }
}
