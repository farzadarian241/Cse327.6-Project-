package com.haatbodol.patterns.strategy;

import com.haatbodol.model.DepreciationEstimate;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Composition helper shared by concrete {@link DepreciationStrategy} implementations to
 * execute condition normalization, 10% floor protection, fair-price window bounds, and
 * percentage formatting without requiring an intermediate abstract strategy superclass.
 */
final class DepreciationValuationHelper {

    static final double MIN_FLOOR_RATIO = 0.10;
    private static final Map<String, Double> CONDITION_MULTIPLIERS;

    static {
        Map<String, Double> multipliers = new LinkedHashMap<>();
        multipliers.put("Like New", 0.92);
        multipliers.put("Good", 0.80);
        multipliers.put("Fair", 0.65);
        multipliers.put("Needs Repair", 0.45);
        CONDITION_MULTIPLIERS = Collections.unmodifiableMap(multipliers);
    }

    @FunctionalInterface
    interface AgeFactorCalculator {
        double compute(int validAgeInMonths);
    }

    @FunctionalInterface
    interface ExplanationFormatter {
        String format(int validAgeInMonths, String canonicalCondition, double conditionMultiplier, double ageFactor);
    }

    private DepreciationValuationHelper() {
    }

    static DepreciationEstimate computeEstimate(
            String categoryName,
            double originalPrice,
            int ageInMonths,
            String condition,
            AgeFactorCalculator ageFactorCalculator,
            ExplanationFormatter explanationFormatter
    ) {
        double validPrice = Math.max(0.0, Double.isNaN(originalPrice) || Double.isInfinite(originalPrice) ? 0.0 : originalPrice);
        int validAge = Math.max(0, ageInMonths);
        String canonicalCondition = getCanonicalCondition(condition);
        double conditionMultiplier = CONDITION_MULTIPLIERS.getOrDefault(canonicalCondition, 0.80);

        double ageFactor = ageFactorCalculator.compute(validAge);
        double calculatedBaseline = validPrice * ageFactor * conditionMultiplier;

        double floorPrice = Math.round(validPrice * MIN_FLOOR_RATIO * 100.0) / 100.0;
        if (calculatedBaseline < floorPrice) {
            calculatedBaseline = floorPrice;
        }

        double baselinePrice = Math.round(calculatedBaseline);
        double suggestedMin = Math.max(floorPrice, Math.round(baselinePrice * 0.92));
        double suggestedMax = Math.min(validPrice, Math.max(suggestedMin, Math.round(baselinePrice * 1.07)));

        double depreciationPercentage = validPrice > 0.0
                ? Math.round(((validPrice - baselinePrice) / validPrice) * 10000.0) / 100.0
                : 0.0;

        String explanation = explanationFormatter.format(validAge, canonicalCondition, conditionMultiplier, ageFactor);

        return new DepreciationEstimate(
                categoryName,
                validPrice,
                validAge,
                canonicalCondition,
                suggestedMin,
                suggestedMax,
                baselinePrice,
                depreciationPercentage,
                explanation
        );
    }

    static String getCanonicalCondition(String condition) {
        if (condition == null || condition.isBlank()) {
            return "Good";
        }
        String normalized = condition.trim();
        for (String key : CONDITION_MULTIPLIERS.keySet()) {
            if (key.equalsIgnoreCase(normalized)) {
                return key;
            }
        }
        return "Good";
    }

    static String formatPercentage(double percentage) {
        double rounded = Math.round(percentage * 10.0) / 10.0;
        if (rounded == Math.rint(rounded)) {
            return Long.toString((long) rounded);
        }
        return Double.toString(rounded);
    }
}
