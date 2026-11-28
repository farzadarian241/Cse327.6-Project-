package com.haatbodol.patterns.composite;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CategoryCompositeTest {

    @Test
    @SuppressWarnings("unchecked")
    void compositeCategoryComputesRecursiveListingCountsAndFlattensDescendants() {
        CompositeCategory electronics = new CompositeCategory("Electronic Devices", "electronic-devices");
        CompositeCategory laptops = new CompositeCategory("Laptops", "laptops");
        LeafCategory macbooks = new LeafCategory(7L, "MacBooks", "macbooks", "Apple laptops", 3);
        LeafCategory windows = new LeafCategory(8L, "Windows & Ultrabooks", "windows-ultrabooks", "Windows laptops", 2);
        LeafCategory phones = new LeafCategory(9L, "Smartphones", "smartphones", "Mobile phones", 4);

        laptops.add(macbooks);
        laptops.add(windows);
        electronics.add(laptops);
        electronics.add(phones);

        assertEquals(5, laptops.getListingCount());
        assertEquals(9, electronics.getListingCount());

        assertEquals(List.of("Laptops", "MacBooks", "Windows & Ultrabooks"), laptops.getDescendantNames());
        assertEquals(
                List.of("Electronic Devices", "Laptops", "MacBooks", "Windows & Ultrabooks", "Smartphones"),
                electronics.getDescendantNames()
        );

        Map<String, Object> treeMap = electronics.toTreeMap();
        assertEquals("COMPOSITE", treeMap.get("node_type"));
        assertEquals(9, treeMap.get("listing_count"));
        List<Map<String, Object>> children = (List<Map<String, Object>>) treeMap.get("children");
        assertEquals(2, children.size());
        assertEquals(5, children.get(0).get("listing_count"));
        assertEquals("LEAF", children.get(1).get("node_type"));
    }

    @Test
    void defaultHierarchyResolvesStrategyRootsAndCaseInsensitiveLookups() {
        CompositeCategory root = CatalogHierarchyService.buildDefaultCategoryTree();

        CategoryNode macbooks = root.findByName("macbooks");
        assertNotNull(macbooks);
        assertEquals("MacBooks", macbooks.getName());
        assertEquals(List.of("MacBooks"), macbooks.getDescendantNames());

        CategoryNode laptops = root.findByName("Laptops");
        assertNotNull(laptops);
        assertEquals(List.of("Laptops", "MacBooks", "Windows & Ultrabooks"), laptops.getDescendantNames());

        CatalogHierarchyService service = new CatalogHierarchyService();
        assertEquals("Electronic Devices", service.resolveStrategyRootCategory("MacBooks"));
        assertEquals("Furniture", service.resolveStrategyRootCategory("Study Desks"));
        assertEquals("Clothing", service.resolveStrategyRootCategory("Winter Jackets"));
        assertNull(service.resolveStrategyRootCategory("NonExistentCategory"));
    }

    @Test
    void compositeCategoryPreventsCyclesAndSelfAddition() {
        CompositeCategory parent = new CompositeCategory("Parent", "parent");
        CompositeCategory child = new CompositeCategory("Child", "child");
        parent.add(child);

        parent.add(parent);
        assertEquals(1, parent.getChildren().size());

        assertThrows(IllegalArgumentException.class, () -> child.add(parent));
        assertTrue(parent.getDescendantNames().contains("Child"));
    }
}
