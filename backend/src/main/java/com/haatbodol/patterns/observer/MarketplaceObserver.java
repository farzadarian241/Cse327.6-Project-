package com.haatbodol.patterns.observer;

import java.util.Map;

/**
 * <h2>Pattern 3: Observer Pattern — {@code MarketplaceObserver}</h2>
 *
 * <p><strong>GoF Participant:</strong> {@code Observer} interface — defines the updating
 * contract for concrete notification channels subscribed to {@link MarketplaceSubject}.</p>
 */
public interface MarketplaceObserver {

    /**
     * Receives a domain event broadcast from a {@link MarketplaceSubject}.
     *
     * @param eventType canonical marketplace event name (e.g. {@code PRICE_DROP}, {@code OFFER_ACCEPTED})
     * @param payload   structured event metadata map
     */
    void update(String eventType, Map<String, Object> payload);
}
