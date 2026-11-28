package com.haatbodol.patterns.composite;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * <h2>Pattern 9B: Composite Pattern (Catalog Hierarchy) — {@code LeafCategory}</h2>
 *
 * <p><strong>GoF Participant:</strong> {@code Leaf} — represents a concrete terminal sub-category
 * (e.g., {@code MacBooks}, {@code Study Desks}, {@code Winter Jackets}) or campus area leaf
 * with no child nodes.</p>
 */
public class LeafCategory implements CategoryNode {

    private final Long categoryId;
    private final String name;
    private final String slug;
    private final String description;
    private int listingCount;

    public LeafCategory(String name, String slug) {
        this(null, name, slug, null, 0);
    }

    public LeafCategory(Long categoryId, String name, String slug, String description, int listingCount) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Category name must not be blank.");
        }
        this.categoryId = categoryId;
        this.name = name.trim();
        this.slug = slug != null && !slug.isBlank() ? slug.trim() : toSlug(this.name);
        this.description = description;
        this.listingCount = Math.max(0, listingCount);
    }

    public void setListingCount(int listingCount) {
        this.listingCount = Math.max(0, listingCount);
    }

    public void addListingCount(int delta) {
        this.listingCount = Math.max(0, this.listingCount + delta);
    }

    @Override
    public Long getCategoryId() {
        return categoryId;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public String getSlug() {
        return slug;
    }

    @Override
    public String getDescription() {
        return description;
    }

    @Override
    public String getNodeType() {
        return "LEAF";
    }

    @Override
    public int getListingCount() {
        return listingCount;
    }

    @Override
    public List<String> getDescendantNames() {
        return List.of(name);
    }

    @Override
    public CategoryNode findByName(String targetName) {
        if (targetName == null || targetName.isBlank()) {
            return null;
        }
        String trimmed = targetName.trim();
        return (name.equalsIgnoreCase(trimmed) || slug.equalsIgnoreCase(trimmed)) ? this : null;
    }

    @Override
    public Map<String, Object> toTreeMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        if (categoryId != null) {
            map.put("category_id", categoryId);
        }
        map.put("node_type", getNodeType());
        map.put("name", name);
        map.put("slug", slug);
        if (description != null && !description.isBlank()) {
            map.put("description", description);
        }
        map.put("listing_count", getListingCount());
        map.put("descendant_names", getDescendantNames());
        map.put("children", List.of());
        return map;
    }

    private static String toSlug(String raw) {
        return raw.toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
    }
}
