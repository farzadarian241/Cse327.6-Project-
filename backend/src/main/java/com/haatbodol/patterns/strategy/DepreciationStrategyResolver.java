package com.haatbodol.patterns.strategy;

import java.util.Locale;
import java.util.Map;

/**
 * Resolves a marketplace category or keyword alias into its matching concrete
 * {@link DepreciationStrategy}, keeping selection logic separate from the GoF
 * {@link DepreciationContext}.
 */
public final class DepreciationStrategyResolver {

    private static final DepreciationStrategy ELECTRONICS = new ElectronicsDepreciationStrategy();
    private static final DepreciationStrategy FURNITURE = new FurnitureDepreciationStrategy();
    private static final DepreciationStrategy CLOTHING = new ClothingDepreciationStrategy();

    private static final Map<String, DepreciationStrategy> EXACT_STRATEGIES = Map.of(
            "electronic devices", ELECTRONICS,
            "electronics", ELECTRONICS,
            "electronic", ELECTRONICS,
            "gadgets", ELECTRONICS,
            "furniture", FURNITURE,
            "clothing", CLOTHING,
            "apparel", CLOTHING,
            "clothes", CLOTHING
    );

    private DepreciationStrategyResolver() {
    }

    /**
     * Resolves the appropriate concrete {@link DepreciationStrategy} for a category name
     * or keyword alias, defaulting to {@link ElectronicsDepreciationStrategy}.
     */
    public static DepreciationStrategy resolve(String category) {
        if (category == null || category.isBlank()) {
            return ELECTRONICS;
        }
        String key = category.trim().toLowerCase(Locale.ROOT);
        DepreciationStrategy exact = EXACT_STRATEGIES.get(key);
        if (exact != null) {
            return exact;
        }

        if (key.contains("electron") || key.contains("device") || key.contains("gadget")
                || key.contains("phone") || key.contains("laptop")) {
            return ELECTRONICS;
        }
        if (key.contains("furnit") || key.contains("desk") || key.contains("chair")
                || key.contains("table") || key.contains("bed")) {
            return FURNITURE;
        }
        if (key.contains("cloth") || key.contains("wear") || key.contains("apparel")
                || key.contains("jacket") || key.contains("shoe")) {
            return CLOTHING;
        }

        return ELECTRONICS;
    }
}
