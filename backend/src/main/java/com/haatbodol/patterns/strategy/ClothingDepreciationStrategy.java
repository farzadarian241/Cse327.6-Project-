package com.haatbodol.patterns.strategy;

import com.haatbodol.model.DepreciationEstimate;

/**
 * <h2>Pattern 2: Strategy Pattern — {@code ClothingDepreciationStrategy}</h2>
 *
 * <p><strong>GoF Participant:</strong> {@code ConcreteStrategy} — implements
 * {@link DepreciationStrategy} directly, modeling pre-owned {@code "Clothing"} with an
 * immediate <strong>45% pre-owned retail drop</strong> plus <strong>0.6% monthly fabric wear</strong>.</p>
 */
public class ClothingDepreciationStrategy implements DepreciationStrategy {

    private static final String CATEGORY_NAME = "Clothing";
    private static final double INITIAL_RESALE_DROP = 0.45;
    private static final double MONTHLY_WEAR_RATE = 0.006;

    @Override
    public String getCategoryName() {
        return CATEGORY_NAME;
    }

    @Override
    public DepreciationEstimate calculate(double originalPrice, int ageInMonths, String condition) {
        return DepreciationValuationHelper.computeEstimate(
                CATEGORY_NAME,
                originalPrice,
                ageInMonths,
                condition,
                this::calculateAgeFactor,
                this::formatExplanation
        );
    }

    private double calculateAgeFactor(int validAge) {
        double decayRatio = INITIAL_RESALE_DROP + (validAge * MONTHLY_WEAR_RATE);
        return Math.max(0.0, 1.0 - decayRatio);
    }

    private String formatExplanation(int validAge, String canonicalCondition, double conditionMultiplier, double ageFactor) {
        String wearDecayPct = DepreciationValuationHelper.formatPercentage(validAge * MONTHLY_WEAR_RATE * 100.0);
        long condPct = Math.round(conditionMultiplier * 100.0);
        return String.format(
                "Pre-owned apparel incurs an immediate 45%% retail resale discount plus mild monthly fabric wear (%s%% over %d mo), evaluated at %d%% for \"%s\" condition.",
                wearDecayPct,
                validAge,
                condPct,
                canonicalCondition
        );
    }
}
