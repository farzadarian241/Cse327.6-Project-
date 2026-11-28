package com.haatbodol.patterns.composite;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * <h2>Pattern 9: Composite Pattern — {@code CartBundleComposite}</h2>
 *
 * <p><strong>GoF Participant:</strong> {@code Composite} — holds zero or more child
 * {@link CartComponent} instances (either {@link SingleListingCartItem} leaves or nested
 * {@link CartBundleComposite} groups) and delegates pricing, savings, item count, and
 * listing-ID aggregation recursively across the subtree.</p>
 *
 * <p>Supports both plain grouping containers (such as a seller campus-meetup group or the
 * root shopping cart with {@code bundleDiscountRate = 0.0}) and discounted multi-item bundles
 * (e.g., {@code bundleDiscountRate = 0.10} for 10% off a bundle).</p>
 */
public class CartBundleComposite implements CartComponent {

    private static final double MAX_DISCOUNT_RATE = 0.90;

    private final String bundleName;
    private final String nodeType;
    private final double bundleDiscountRate;
    private final Long sellerId;
    private final String pickupLocation;
    private final List<CartComponent> children = new ArrayList<>();

    public CartBundleComposite(String bundleName) {
        this(bundleName, "GROUP", 0.0, null, null);
    }

    public CartBundleComposite(String bundleName, double bundleDiscountRate) {
        this(bundleName, bundleDiscountRate > 0.0 ? "BUNDLE" : "GROUP", bundleDiscountRate, null, null);
    }

    public CartBundleComposite(
            String bundleName,
            String nodeType,
            double bundleDiscountRate,
            Long sellerId,
            String pickupLocation
    ) {
        this.bundleName = bundleName != null && !bundleName.isBlank() ? bundleName.trim() : "Cart Group";
        this.nodeType = nodeType != null && !nodeType.isBlank() ? nodeType.trim() : "GROUP";
        if (Double.isNaN(bundleDiscountRate) || Double.isInfinite(bundleDiscountRate) || bundleDiscountRate <= 0.0) {
            this.bundleDiscountRate = 0.0;
        } else {
            this.bundleDiscountRate = Math.min(bundleDiscountRate, MAX_DISCOUNT_RATE);
        }
        this.sellerId = sellerId;
        this.pickupLocation = pickupLocation;
    }

    /**
     * Adds a child {@link CartComponent} to this composite. Ignores {@code null} and rejects
     * direct self-addition or ancestor cycles to keep the hierarchy acyclic.
     *
     * @param component child leaf or sub-composite
     */
    public void add(CartComponent component) {
        if (component == null || component == this) {
            return;
        }
        if (component instanceof CartBundleComposite other && other.containsComponent(this)) {
            throw new IllegalArgumentException("Cyclic bundle composition is not allowed.");
        }
        children.add(component);
    }

    /**
     * Removes a direct child {@link CartComponent} from this composite.
     *
     * @param component child to remove
     * @return {@code true} if the child was present and removed
     */
    public boolean remove(CartComponent component) {
        return children.remove(component);
    }

    /**
     * Removes all children from this composite.
     */
    public void clear() {
        children.clear();
    }

    /**
     * Returns an immutable snapshot of this composite's direct children.
     */
    public List<CartComponent> getChildren() {
        return List.copyOf(children);
    }

    public double getBundleDiscountRate() {
        return bundleDiscountRate;
    }

    public Long getSellerId() {
        return sellerId;
    }

    public String getPickupLocation() {
        return pickupLocation;
    }

    @Override
    public String getTitle() {
        return bundleName;
    }

    @Override
    public double getEffectivePrice() {
        double subtotal = 0.0;
        for (CartComponent child : children) {
            subtotal += child.getEffectivePrice();
        }
        double discounted = subtotal * (1.0 - bundleDiscountRate);
        return roundCurrency(discounted);
    }

    @Override
    public double getOriginalPrice() {
        double total = 0.0;
        for (CartComponent child : children) {
            total += child.getOriginalPrice();
        }
        return roundCurrency(total);
    }

    @Override
    public int getItemCount() {
        int count = 0;
        for (CartComponent child : children) {
            count += child.getItemCount();
        }
        return count;
    }

    @Override
    public List<Long> getListingIds() {
        List<Long> ids = new ArrayList<>();
        for (CartComponent child : children) {
            ids.addAll(child.getListingIds());
        }
        return List.copyOf(ids);
    }

    @Override
    public Map<String, Object> toSummaryMap() {
        List<Map<String, Object>> childMaps = new ArrayList<>(children.size());
        for (CartComponent child : children) {
            childMaps.add(child.toSummaryMap());
        }

        Map<String, Object> map = new LinkedHashMap<>();
        map.put("node_type", nodeType);
        map.put("title", bundleName);
        if (sellerId != null) {
            map.put("seller_id", sellerId);
        }
        if (pickupLocation != null && !pickupLocation.isBlank()) {
            map.put("pickup_location", pickupLocation);
        }
        if (bundleDiscountRate > 0.0) {
            map.put("bundle_discount_rate", bundleDiscountRate);
        }
        map.put("item_count", getItemCount());
        map.put("listing_ids", getListingIds());
        map.put("original_price", getOriginalPrice());
        map.put("effective_price", getEffectivePrice());
        map.put("savings", getTotalSavings());
        map.put("children", childMaps);
        return map;
    }

    private boolean containsComponent(CartComponent target) {
        if (this == target) {
            return true;
        }
        for (CartComponent child : children) {
            if (child == target) {
                return true;
            }
            if (child instanceof CartBundleComposite nested && nested.containsComponent(target)) {
                return true;
            }
        }
        return false;
    }

    private static double roundCurrency(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value) || value <= 0.0) {
            return 0.0;
        }
        return Math.round(value * 100.0) / 100.0;
    }
}
