package com.haatbodol.patterns.observer;

import java.util.Map;

/**
 * <h2>Pattern 3: Observer Pattern — {@code MarketplaceSubject}</h2>
 *
 * <p><strong>GoF Participant:</strong> {@code Subject} interface — manages subscriber
 * registration and broadcasts domain events to attached {@link MarketplaceObserver}s.</p>
 */
public interface MarketplaceSubject {

    void subscribe(MarketplaceObserver observer);

    void unsubscribe(MarketplaceObserver observer);

    void notifyObservers(String eventType, Map<String, Object> payload);
}
