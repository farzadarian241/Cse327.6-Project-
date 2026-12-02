package com.haatbodol.patterns.strategy;

import com.haatbodol.model.DepreciationEstimate;

/**
 * <h2>Pattern 2: Strategy Pattern — {@code FurnitureDepreciationStrategy}</h2>
 *
 * <p><strong>GoF Participant:</strong> {@code ConcreteStrategy} — implements
 * {@link DepreciationStrategy} directly, modeling durable household and dorm
 * {@code "Furniture"} with a gradual <strong>0.8% monthly time decay</strong>.</p>
 */
public class FurnitureDepreciationStrategy implements DepreciationStrategy {

    private static final String CATEGORY_NAME = "Furniture";
    private static final double MONTHLY_DECAY_RATE = 0.008;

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
        double decayRatio = validAge * MONTHLY_DECAY_RATE;
        return Math.max(0.0, 1.0 - decayRatio);
    }

    private String formatExplanation(int validAge, String canonicalCondition, double conditionMultiplier, double ageFactor) {
        String ageDecayPct = DepreciationValuationHelper.formatPercentage((1.0 - ageFactor) * 100.0);
        long condPct = Math.round(conditionMultiplier * 100.0);
        return String.format(
                "Furniture retains core structural value over time (gradual %s%% time decay over %d mo), with valuation heavily determined by \"%s\" physical condition (%d%% multiplier).",
                ageDecayPct,
                validAge,
                canonicalCondition,
                condPct
        );
    }
}
