package com.haatbodol.patterns.strategy;

import com.haatbodol.model.DepreciationEstimate;

import java.util.Objects;

/**
 * <h2>Pattern 2: Strategy Pattern — {@code DepreciationContext}</h2>
 *
 * <p><strong>GoF Participant:</strong> {@code Context} — maintains a single reference to a
 * {@link DepreciationStrategy}, allows runtime strategy swapping via
 * {@link #setStrategy(DepreciationStrategy)}, and delegates valuation execution directly to
 * the active strategy.</p>
 */
public class DepreciationContext {

    private DepreciationStrategy strategy;

    public DepreciationContext() {
        this.strategy = new ElectronicsDepreciationStrategy();
    }

    public DepreciationContext(DepreciationStrategy initialStrategy) {
        setStrategy(initialStrategy);
    }

    /**
     * Dynamically switches the active {@link DepreciationStrategy} on this context.
     *
     * @param strategy new strategy to execute
     */
    public void setStrategy(DepreciationStrategy strategy) {
        this.strategy = Objects.requireNonNull(strategy, "DepreciationStrategy must not be null");
    }

    /**
     * Returns the currently configured {@link DepreciationStrategy}.
     *
     * @return current strategy
     */
    public DepreciationStrategy getStrategy() {
        return strategy;
    }

    /**
     * Executes valuation using the currently active {@link DepreciationStrategy}.
     *
     * @param originalPrice original retail purchase price in BDT
     * @param ageInMonths   age of item in months
     * @param condition     physical condition label
     * @return {@link DepreciationEstimate} produced by the active strategy
     */
    public DepreciationEstimate calculate(double originalPrice, int ageInMonths, String condition) {
        if (strategy == null) {
            throw new IllegalStateException("No DepreciationStrategy has been set on DepreciationContext.");
        }
        return strategy.calculate(originalPrice, ageInMonths, condition);
    }
}
