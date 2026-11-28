package com.haatbodol.controller;

import com.haatbodol.patterns.composite.CatalogHierarchyService;
import com.haatbodol.patterns.composite.CategoryNode;
import com.haatbodol.patterns.composite.CompositeCategory;
import com.haatbodol.security.AuthenticatedUser;
import com.haatbodol.security.JwtService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * REST Controller exposing the hierarchical Category &amp; Campus Location Composite trees
 * ({@code GET /api/categories/tree}) with live recursive {@code AVAILABLE} listing counts.
 */
@RestController
@RequestMapping("/api/categories")
public class CategoryController {

    private final CatalogHierarchyService catalogHierarchyService;
    private final JwtService jwtService;

    public CategoryController(CatalogHierarchyService catalogHierarchyService, JwtService jwtService) {
        this.catalogHierarchyService = catalogHierarchyService;
        this.jwtService = jwtService;
    }

    @GetMapping("/tree")
    public ResponseEntity<Map<String, Object>> getCategoryAndLocationTree(HttpServletRequest request) {
        AuthenticatedUser requester = jwtService.extractAuthenticatedUser(request);
        Long excludedSellerId = requester != null ? requester.getUserId() : null;

        CompositeCategory categoryTree = catalogHierarchyService.getCategoryTree(excludedSellerId);
        CompositeCategory locationTree = catalogHierarchyService.getLocationTree(excludedSellerId);

        List<Map<String, Object>> topCategories = new ArrayList<>();
        for (CategoryNode branch : categoryTree.getChildren()) {
            topCategories.add(branch.toTreeMap());
        }

        List<Map<String, Object>> topLocations = new ArrayList<>();
        for (CategoryNode branch : locationTree.getChildren()) {
            topLocations.add(branch.toTreeMap());
        }

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("success", true);
        resp.put("totalAvailable", categoryTree.getListingCount());
        resp.put("categoryTree", categoryTree.toTreeMap());
        resp.put("categories", topCategories);
        resp.put("leafCategories", catalogHierarchyService.listSelectableCategories(categoryTree));
        resp.put("locationTree", locationTree.toTreeMap());
        resp.put("locations", topLocations);
        return ResponseEntity.ok(resp);
    }
}
