package com.haatbodol.patterns.composite;

import java.util.List;
import java.util.Map;

/**
 * <h2>Pattern 9: Composite Pattern — {@code CartComponent}</h2>
 *
 * <p><strong>GoF Classification:</strong> Structural Pattern (Composite)</p>
 * <p><strong>GoF Participant:</strong> {@code Component} (Interface) — declares the uniform
 * contract implemented by both individual cart listings ({@link SingleListingCartItem} leaves)
 * and grouped bundles/seller meetup containers ({@link CartBundleComposite} composites).</p>
 *
 * <p>Allows clients such as {@code CartController} and checkout summary builders to compute
 * effective totals, retail savings, item counts, listing identifiers, and JSON trees uniformly
 * regardless of nesting depth.</p>
 */
public interface CartComponent {

    /**
     * Returns the display title of this item, seller meetup group, or bundle.
     */
    String getTitle();

    /**
     * Returns the effective payable price (agreed offer price or asking price for a leaf,
     * or discounted sum of children for a composite).
     */
    double getEffectivePrice();

    /**
     * Returns the baseline original retail price (clamped to at least {@link #getEffectivePrice()}
     * when retail price is absent or lower).
     */
    double getOriginalPrice();

    /**
     * Returns total savings relative to original retail price (never negative).
     */
    default double getTotalSavings() {
        double savings = getOriginalPrice() - getEffectivePrice();
        if (savings <= 0.0) {
            return 0.0;
        }
        return Math.round(savings * 100.0) / 100.0;
    }

    /**
     * Returns the total number of individual listings represented by this component subtree.
     */
    int getItemCount();

    /**
     * Returns the ordered list of all listing IDs contained in this component subtree.
     */
    List<Long> getListingIds();

    /**
     * Serializes this component (and any nested children) into a JSON-ready summary map.
     */
    Map<String, Object> toSummaryMap();
}
