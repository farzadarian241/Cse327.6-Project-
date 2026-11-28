package com.haatbodol.patterns.composite;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * <h2>Pattern 9B: Composite Pattern (Catalog Hierarchy) — {@code CompositeCategory}</h2>
 *
 * <p><strong>GoF Participant:</strong> {@code Composite} — represents a parent category
 * (e.g., {@code Electronic Devices}, {@code Laptops}) or campus zone containing child
 * {@link CategoryNode} instances. Delegates {@link #getListingCount()} and
 * {@link #getDescendantNames()} recursively across its subtree.</p>
 */
public class CompositeCategory implements CategoryNode {

    private final Long categoryId;
    private final String name;
    private final String slug;
    private final String description;
    private final String nodeType;
    private int directListingCount;
    private final List<CategoryNode> children = new ArrayList<>();

    public CompositeCategory(String name, String slug) {
        this(null, name, slug, null, "COMPOSITE", 0);
    }

    public CompositeCategory(
            Long categoryId,
            String name,
            String slug,
            String description,
            String nodeType,
            int directListingCount
    ) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Composite category name must not be blank.");
        }
        this.categoryId = categoryId;
        this.name = name.trim();
        this.slug = slug != null && !slug.isBlank() ? slug.trim() : toSlug(this.name);
        this.description = description;
        this.nodeType = nodeType != null && !nodeType.isBlank() ? nodeType.trim() : "COMPOSITE";
        this.directListingCount = Math.max(0, directListingCount);
    }

    public void add(CategoryNode child) {
        if (child == null || child == this) {
            return;
        }
        if (child instanceof CompositeCategory other && other.containsNode(this)) {
            throw new IllegalArgumentException("Cyclic category hierarchy is not allowed.");
        }
        children.add(child);
    }

    public boolean remove(CategoryNode child) {
        return children.remove(child);
    }

    public List<CategoryNode> getChildren() {
        return List.copyOf(children);
    }

    public void setDirectListingCount(int directListingCount) {
        this.directListingCount = Math.max(0, directListingCount);
    }

    public void addDirectListingCount(int delta) {
        this.directListingCount = Math.max(0, this.directListingCount + delta);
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
        return nodeType;
    }

    @Override
    public int getListingCount() {
        int total = directListingCount;
        for (CategoryNode child : children) {
            total += child.getListingCount();
        }
        return total;
    }

    @Override
    public List<String> getDescendantNames() {
        Set<String> names = new LinkedHashSet<>();
        names.add(name);
        for (CategoryNode child : children) {
            names.addAll(child.getDescendantNames());
        }
        return List.copyOf(names);
    }

    @Override
    public CategoryNode findByName(String targetName) {
        if (targetName == null || targetName.isBlank()) {
            return null;
        }
        String trimmed = targetName.trim();
        if (name.equalsIgnoreCase(trimmed) || slug.equalsIgnoreCase(trimmed)) {
            return this;
        }
        for (CategoryNode child : children) {
            CategoryNode match = child.findByName(trimmed);
            if (match != null) {
                return match;
            }
        }
        return null;
    }

    @Override
    public Map<String, Object> toTreeMap() {
        List<Map<String, Object>> childMaps = new ArrayList<>(children.size());
        for (CategoryNode child : children) {
            childMaps.add(child.toTreeMap());
        }

        Map<String, Object> map = new LinkedHashMap<>();
        if (categoryId != null) {
            map.put("category_id", categoryId);
        }
        map.put("node_type", nodeType);
        map.put("name", name);
        map.put("slug", slug);
        if (description != null && !description.isBlank()) {
            map.put("description", description);
        }
        map.put("listing_count", getListingCount());
        map.put("descendant_names", getDescendantNames());
        map.put("children", childMaps);
        return map;
    }

    private boolean containsNode(CategoryNode target) {
        if (this == target) {
            return true;
        }
        for (CategoryNode child : children) {
            if (child == target) {
                return true;
            }
            if (child instanceof CompositeCategory nested && nested.containsNode(target)) {
                return true;
            }
        }
        return false;
    }

    private static String toSlug(String raw) {
        return raw.toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
    }
}
