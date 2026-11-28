package com.haatbodol.patterns.composite;

import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CartCompositeTest {

    @Test
    void leafComputesEffectivePriceSavingsAndClampsMissingOriginalPrice() {
        SingleListingCartItem discounted = new SingleListingCartItem(
                11L, 5L, "Nadia", "MacBook Air M1", "Electronic Devices",
                "NSU Gate", 110000.0, 68000.0, 42L
        );

        assertEquals(1, discounted.getItemCount());
        assertEquals(List.of(11L), discounted.getListingIds());
        assertEquals(68000.0, discounted.getEffectivePrice());
        assertEquals(110000.0, discounted.getOriginalPrice());
        assertEquals(42000.0, discounted.getTotalSavings());
        assertTrue(discounted.isNegotiatedOffer());

        // When original retail price is lower/missing, originalPrice clamps to effectivePrice so savings >= 0
        SingleListingCartItem noOriginal = new SingleListingCartItem(
                12L, 5L, "Nadia", "Mouse", "Electronic Devices",
                "NSU Gate", 0.0, 1500.0, null
        );
        assertEquals(1500.0, noOriginal.getOriginalPrice());
        assertEquals(0.0, noOriginal.getTotalSavings());
        assertFalse(noOriginal.isNegotiatedOffer());
    }

    @Test
    @SuppressWarnings("unchecked")
    void nestedBundlesAndGroupsAggregateUniformlyThroughCartComponent() {
        CartComponent desk = new SingleListingCartItem(
                1L, 10L, "Tariq", "Wooden Study Desk", "Furniture",
                "Bashundhara", 12000.0, 8000.0, null
        );
        CartComponent chair = new SingleListingCartItem(
                2L, 10L, "Tariq", "Ergonomic Chair", "Furniture",
                "Bashundhara", 10000.0, 7000.0, 99L
        );
        CartComponent lamp = new SingleListingCartItem(
                3L, 20L, "Sadia", "Desk Lamp", "Electronic Devices",
                "Dhanmondi", 2500.0, 1500.0, null
        );

        // Nested discounted study bundle (10% off 15,000 = 13,500)
        CartBundleComposite studyBundle = new CartBundleComposite("Study Setup Bundle", 0.10);
        studyBundle.add(desk);
        studyBundle.add(chair);

        assertEquals(2, studyBundle.getItemCount());
        assertEquals(13500.0, studyBundle.getEffectivePrice());
        assertEquals(22000.0, studyBundle.getOriginalPrice());
        assertEquals(8500.0, studyBundle.getTotalSavings());
        assertEquals(List.of(1L, 2L), studyBundle.getListingIds());

        // Root cart composite combining nested bundle + standalone leaf
        CartBundleComposite rootCart = new CartBundleComposite("Shopping Cart");
        rootCart.add(studyBundle);
        rootCart.add(lamp);

        assertEquals(3, rootCart.getItemCount());
        assertEquals(15000.0, rootCart.getEffectivePrice());
        assertEquals(24500.0, rootCart.getOriginalPrice());
        assertEquals(9500.0, rootCart.getTotalSavings());
        assertEquals(List.of(1L, 2L, 3L), rootCart.getListingIds());

        Map<String, Object> summary = rootCart.toSummaryMap();
        assertEquals("GROUP", summary.get("node_type"));
        assertEquals(3, summary.get("item_count"));
        List<Map<String, Object>> children = (List<Map<String, Object>>) summary.get("children");
        assertEquals(2, children.size());
        assertEquals("BUNDLE", children.get(0).get("node_type"));
        assertEquals("ITEM", children.get(1).get("node_type"));
    }

    @Test
    void compositePreventsSelfAdditionAndCycles() {
        CartBundleComposite parent = new CartBundleComposite("Parent Bundle", 0.05);
        CartBundleComposite child = new CartBundleComposite("Child Bundle", 0.05);
        parent.add(child);

        // Self-addition is ignored cleanly
        parent.add(parent);
        assertEquals(1, parent.getChildren().size());

        // Cyclic nesting throws IllegalArgumentException
        assertThrows(IllegalArgumentException.class, () -> child.add(parent));
    }

    @Test
    @SuppressWarnings("unchecked")
    void assemblerGroupsCartRowsBySellerAndPrefersAgreedOfferPrice() {
        Map<String, Object> row1 = new LinkedHashMap<>();
        row1.put("listing_id", 101L);
        row1.put("seller_id", 7L);
        row1.put("seller_name", "Farzad");
        row1.put("title", "Sony WH-1000XM4");
        row1.put("category", "Electronic Devices");
        row1.put("pickup_location", "NSU Plaza");
        row1.put("original_price", 32000.0);
        row1.put("current_asking_price", 20000.0);
        row1.put("agreed_price", 16000.0);
        row1.put("session_id", 55L);

        Map<String, Object> row2 = new LinkedHashMap<>();
        row2.put("listing_id", 102L);
        row2.put("seller_id", 7L);
        row2.put("seller_name", "Farzad");
        row2.put("title", "MX Master 3S");
        row2.put("category", "Electronic Devices");
        row2.put("pickup_location", "NSU Plaza");
        row2.put("original_price", 11000.0);
        row2.put("current_asking_price", 7000.0);
        row2.put("agreed_price", null);
        row2.put("session_id", null);

        Map<String, Object> row3 = new LinkedHashMap<>();
        row3.put("listing_id", 103L);
        row3.put("seller_id", 9L);
        row3.put("seller_name", "Zarifa");
        row3.put("title", "Compact Bookshelf");
        row3.put("category", "Furniture");
        row3.put("pickup_location", "Dhanmondi 27");
        row3.put("original_price", 5000.0);
        row3.put("current_asking_price", 3000.0);
        row3.put("agreed_price", null);
        row3.put("session_id", null);

        CartBundleComposite cartTree = CartHierarchyAssembler.fromCartItems(List.of(row1, row2, row3));

        assertEquals(3, cartTree.getItemCount());
        assertEquals(26000.0, cartTree.getEffectivePrice());
        assertEquals(48000.0, cartTree.getOriginalPrice());
        assertEquals(22000.0, cartTree.getTotalSavings());
        assertEquals(List.of(101L, 102L, 103L), cartTree.getListingIds());

        // Grouped into 2 seller meetup composites (Farzad with 2 items, Zarifa with 1 item)
        assertEquals(2, cartTree.getChildren().size());
        CartComponent farzadGroup = cartTree.getChildren().get(0);
        assertEquals("Meetup with Farzad", farzadGroup.getTitle());
        assertEquals(2, farzadGroup.getItemCount());
        assertEquals(23000.0, farzadGroup.getEffectivePrice());

        Map<String, Object> summary = cartTree.toSummaryMap();
        List<Map<String, Object>> sellerGroups = (List<Map<String, Object>>) summary.get("children");
        assertEquals("SELLER_GROUP", sellerGroups.get(0).get("node_type"));
        assertEquals("NSU Plaza", sellerGroups.get(0).get("pickup_location"));
    }

    @Test
    void assemblerHandlesEmptyOrNullCartGracefully() {
        CartBundleComposite empty = CartHierarchyAssembler.fromCartItems(List.of());
        assertEquals(0, empty.getItemCount());
        assertEquals(0.0, empty.getEffectivePrice());
        assertEquals(0.0, empty.getTotalSavings());
        assertTrue(empty.getListingIds().isEmpty());

        CartBundleComposite fromNull = CartHierarchyAssembler.fromCartItems(null);
        assertEquals(0, fromNull.getItemCount());
    }
}
