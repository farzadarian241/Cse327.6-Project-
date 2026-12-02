package com.haatbodol.patterns.strategy;

import com.haatbodol.model.DepreciationEstimate;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DepreciationStrategyTest {

    @Test
    void electronicsStrategyAppliesEarlyAndLaterDecayCurves() {
        ElectronicsDepreciationStrategy strategy = new ElectronicsDepreciationStrategy();
        assertEquals("Electronic Devices", strategy.getCategoryName());

        // 10 months <= 24: decay = 10 * 2.2% = 22%, ageFactor = 0.78, Good = 0.80 => 10000 * 0.78 * 0.80 = 6240
        DepreciationEstimate at10Months = strategy.calculate(10000.0, 10, "Good");
        assertEquals("Electronic Devices", at10Months.getCategory());
        assertEquals(6240.0, at10Months.getBaselinePrice());
        assertEquals(37.6, at10Months.getDepreciationPercentage());
        assertTrue(at10Months.getSuggestedMin() <= at10Months.getBaselinePrice());
        assertTrue(at10Months.getSuggestedMax() >= at10Months.getBaselinePrice());
        assertNotNull(at10Months.getExplanation());

        // 24 months boundary: decay = 24 * 2.2% = 52.8%, ageFactor = 0.472, Like New = 0.92 => 10000 * 0.472 * 0.92 = 4342.4 -> 4342
        DepreciationEstimate at24Months = strategy.calculate(10000.0, 24, "Like New");
        assertEquals(4342.0, at24Months.getBaselinePrice());

        // 36 months > 24: decay = 52.8% + 12 * 1.0% = 64.8%, ageFactor = 0.352, Good = 0.80 => 10000 * 0.352 * 0.80 = 2816
        DepreciationEstimate at36Months = strategy.calculate(10000.0, 36, "Good");
        assertEquals(2816.0, at36Months.getBaselinePrice());
    }

    @Test
    void furnitureStrategyAppliesGradualMonthlyDecay() {
        FurnitureDepreciationStrategy strategy = new FurnitureDepreciationStrategy();
        assertEquals("Furniture", strategy.getCategoryName());

        // 15 months: decay = 15 * 0.8% = 12%, ageFactor = 0.88, Good = 0.80 => 10000 * 0.88 * 0.80 = 7040
        DepreciationEstimate estimate = strategy.calculate(10000.0, 15, "Good");
        assertEquals("Furniture", estimate.getCategory());
        assertEquals(7040.0, estimate.getBaselinePrice());
        assertEquals(29.6, estimate.getDepreciationPercentage());
        assertTrue(estimate.getExplanation().contains("Furniture"));
    }

    @Test
    void clothingStrategyAppliesInitialDropAndMonthlyWear() {
        ClothingDepreciationStrategy strategy = new ClothingDepreciationStrategy();
        assertEquals("Clothing", strategy.getCategoryName());

        // 0 months: initial drop = 45%, ageFactor = 0.55, Like New = 0.92 => 2000 * 0.55 * 0.92 = 1012
        DepreciationEstimate at0Months = strategy.calculate(2000.0, 0, "Like New");
        assertEquals(1012.0, at0Months.getBaselinePrice());

        // 10 months: decay = 45% + 10 * 0.6% = 51%, ageFactor = 0.49, Good = 0.80 => 2000 * 0.49 * 0.80 = 784
        DepreciationEstimate at10Months = strategy.calculate(2000.0, 10, "Good");
        assertEquals(784.0, at10Months.getBaselinePrice());
        assertTrue(at10Months.getExplanation().contains("45%"));
    }

    @Test
    void allFourConditionMultipliersAndCaseInsensitiveFallbackWorkCorrectly() {
        FurnitureDepreciationStrategy strategy = new FurnitureDepreciationStrategy();
        // 0 months => ageFactor = 1.0, so baseline = 10000 * multiplier
        assertEquals(9200.0, strategy.calculate(10000.0, 0, "Like New").getBaselinePrice());
        assertEquals(8000.0, strategy.calculate(10000.0, 0, "Good").getBaselinePrice());
        assertEquals(6500.0, strategy.calculate(10000.0, 0, "Fair").getBaselinePrice());
        assertEquals(4500.0, strategy.calculate(10000.0, 0, "Needs Repair").getBaselinePrice());

        // Case-insensitive and unrecognized fallback to Good (0.80)
        DepreciationEstimate lowercase = strategy.calculate(10000.0, 0, "  like new ");
        assertEquals("Like New", lowercase.getCondition());
        assertEquals(9200.0, lowercase.getBaselinePrice());

        DepreciationEstimate unknown = strategy.calculate(10000.0, 0, "UnknownCondition");
        assertEquals("Good", unknown.getCondition());
        assertEquals(8000.0, unknown.getBaselinePrice());
    }

    @Test
    void enforcesTenPercentMinimumFloorProtection() {
        ElectronicsDepreciationStrategy electronics = new ElectronicsDepreciationStrategy();
        // 120 months => decay > 100%, ageFactor = 0.0 -> clamped to 10% floor = 1500
        DepreciationEstimate ancientPhone = electronics.calculate(15000.0, 120, "Needs Repair");
        assertEquals(1500.0, ancientPhone.getBaselinePrice());
        assertEquals(1500.0, ancientPhone.getSuggestedMin());
        assertTrue(ancientPhone.getSuggestedMax() >= 1500.0);
        assertEquals(90.0, ancientPhone.getDepreciationPercentage());

        ClothingDepreciationStrategy clothing = new ClothingDepreciationStrategy();
        DepreciationEstimate oldJacket = clothing.calculate(5000.0, 100, "Needs Repair");
        assertEquals(500.0, oldJacket.getBaselinePrice());
        assertEquals(500.0, oldJacket.getSuggestedMin());

        // Negative age and zero price safety
        DepreciationEstimate zeroPrice = electronics.calculate(-500.0, -5, null);
        assertEquals(0.0, zeroPrice.getOriginalPrice());
        assertEquals(0, zeroPrice.getAgeInMonths());
        assertEquals(0.0, zeroPrice.getBaselinePrice());
        assertEquals(0.0, zeroPrice.getDepreciationPercentage());
    }

    @Test
    void depreciationContextResolvesSwapsAndExecutesStrategies() {
        assertInstanceOf(ElectronicsDepreciationStrategy.class, DepreciationStrategyResolver.resolve("Electronic Devices"));
        assertInstanceOf(ElectronicsDepreciationStrategy.class, DepreciationStrategyResolver.resolve("Used Laptop"));
        assertInstanceOf(FurnitureDepreciationStrategy.class, DepreciationStrategyResolver.resolve("Furniture"));
        assertInstanceOf(FurnitureDepreciationStrategy.class, DepreciationStrategyResolver.resolve("Study Desk"));
        assertInstanceOf(ClothingDepreciationStrategy.class, DepreciationStrategyResolver.resolve("Clothing"));
        assertInstanceOf(ClothingDepreciationStrategy.class, DepreciationStrategyResolver.resolve("Winter Jacket"));
        assertInstanceOf(ElectronicsDepreciationStrategy.class, DepreciationStrategyResolver.resolve(null));

        DepreciationContext context = new DepreciationContext();

        // Runtime strategy swapping
        FurnitureDepreciationStrategy furniture = new FurnitureDepreciationStrategy();
        context.setStrategy(furniture);
        assertEquals(furniture, context.getStrategy());
        assertEquals("Furniture", context.calculate(5000.0, 5, "Good").getCategory());

        // Swapping via resolver
        context.setStrategy(DepreciationStrategyResolver.resolve("Clothing"));
        DepreciationEstimate clothingEstimate = context.calculate(4000.0, 0, "Like New");
        assertEquals("Clothing", clothingEstimate.getCategory());
        assertInstanceOf(ClothingDepreciationStrategy.class, context.getStrategy());

        assertThrows(NullPointerException.class, () -> context.setStrategy(null));
    }
}
