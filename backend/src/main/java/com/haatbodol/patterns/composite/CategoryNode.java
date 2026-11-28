package com.haatbodol.patterns.composite;

import java.util.List;
import java.util.Map;

/**
 * <h2>Pattern 9B: Composite Pattern (Catalog Hierarchy) — {@code CategoryNode}</h2>
 *
 * <p><strong>GoF Classification:</strong> Structural Pattern (Composite)</p>
 * <p><strong>GoF Participant:</strong> {@code Component} (Interface) — unifies individual leaf
 * sub-categories ({@link LeafCategory}) and parent category/campus containers
 * ({@link CompositeCategory}) so listing counts and descendant filter expansion
 * ({@code WHERE p.category IN (...)}) work uniformly across arbitrary tree depths.</p>
 */
public interface CategoryNode {

    Long getCategoryId();

    String getName();

    String getSlug();

    String getDescription();

    String getNodeType();

    /**
     * Returns the recursive count of available listings in this node and all descendants.
     */
    int getListingCount();

    /**
     * Flattens this node's name and all descendant node names for SQL {@code IN (...)} queries.
     */
    List<String> getDescendantNames();

    /**
     * Recursively searches this subtree for a node matching {@code name} (case-insensitive).
     */
    CategoryNode findByName(String name);

    /**
     * Serializes this node and its subtree into a JSON-ready tree map.
     */
    Map<String, Object> toTreeMap();
}
