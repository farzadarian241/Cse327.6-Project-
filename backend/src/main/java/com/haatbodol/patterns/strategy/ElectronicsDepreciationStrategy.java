package com.haatbodol.patterns.strategy;

import com.haatbodol.model.DepreciationEstimate;

/**
 * <h2>Pattern 2: Strategy Pattern — {@code ElectronicsDepreciationStrategy}</h2>
 *
 * <p><strong>GoF Participant:</strong> {@code ConcreteStrategy} — implements
 * {@link DepreciationStrategy} directly, modeling accelerated technological obsolescence
 * and battery degradation for {@code "Electronic Devices"}:
 * <strong>2.2% decay per month</strong> for the first 24 months, followed by
 * <strong>1.0% decay per month</strong> from month 25 onward.</p>
 */
public class ElectronicsDepreciationStrategy implements DepreciationStrategy {

    private static final String CATEGORY_NAME = "Electronic Devices";
    private static final double EARLY_MONTHLY_DECAY_RATE = 0.022;
    private static final double LATER_MONTHLY_DECAY_RATE = 0.010;
    private static final int ACCELERATED_MONTHS_THRESHOLD = 24;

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
        double decayRatio;
        if (validAge <= ACCELERATED_MONTHS_THRESHOLD) {
            decayRatio = validAge * EARLY_MONTHLY_DECAY_RATE;
        } else {
            decayRatio = (ACCELERATED_MONTHS_THRESHOLD * EARLY_MONTHLY_DECAY_RATE)
                    + ((validAge - ACCELERATED_MONTHS_THRESHOLD) * LATER_MONTHLY_DECAY_RATE);
        }
        return Math.max(0.0, 1.0 - decayRatio);
    }

    private String formatExplanation(int validAge, String canonicalCondition, double conditionMultiplier, double ageFactor) {
        String ageDecayPct = DepreciationValuationHelper.formatPercentage((1.0 - ageFactor) * 100.0);
        long condPct = Math.round(conditionMultiplier * 100.0);
        return String.format(
                "Electronics experience accelerated decay (%s%% over %d mo) due to fast technological updates, adjusted by %d%% for \"%s\" condition.",
                ageDecayPct,
                validAge,
                condPct,
                canonicalCondition
        );
    }
}
