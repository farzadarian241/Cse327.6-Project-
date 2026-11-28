package com.haatbodol.patterns.composite;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * <h2>Pattern 9: Composite Pattern — {@code CartHierarchyAssembler}</h2>
 *
 * <p>Assembles flat cart query rows into a 2-level {@link CartComponent} hierarchy:
 * a root {@code Shopping Cart} composite containing one {@link CartBundleComposite} per
 * seller (representing a shared campus meetup group), each holding {@link SingleListingCartItem}
 * leaves.</p>
 */
public final class CartHierarchyAssembler {

    private CartHierarchyAssembler() {
        // Utility class
    }

    /**
     * Converts raw cart item rows into a structured {@link CartBundleComposite} tree grouped by seller.
     *
     * @param cartRows list of cart row maps returned by {@code CartController}
     * @return root {@link CartBundleComposite} representing the entire shopping cart
     */
    public static CartBundleComposite fromCartItems(List<Map<String, Object>> cartRows) {
        CartBundleComposite root = new CartBundleComposite("Shopping Cart", "CART_ROOT", 0.0, null, null);
        if (cartRows == null || cartRows.isEmpty()) {
            return root;
        }

        Map<String, CartBundleComposite> groupsBySeller = new LinkedHashMap<>();
        for (Map<String, Object> row : cartRows) {
            if (row == null) {
                continue;
            }
            SingleListingCartItem leaf = SingleListingCartItem.fromCartRow(row);
            String groupKey = leaf.getSellerId() != null
                    ? "seller:" + leaf.getSellerId()
                    : "seller:" + leaf.getSellerName();

            CartBundleComposite sellerGroup = groupsBySeller.computeIfAbsent(groupKey, ignored ->
                    new CartBundleComposite(
                            "Meetup with " + leaf.getSellerName(),
                            "SELLER_GROUP",
                            0.0,
                            leaf.getSellerId(),
                            leaf.getPickupLocation()
                    )
            );
            sellerGroup.add(leaf);
        }

        for (CartBundleComposite group : groupsBySeller.values()) {
            root.add(group);
        }
        return root;
    }
}
