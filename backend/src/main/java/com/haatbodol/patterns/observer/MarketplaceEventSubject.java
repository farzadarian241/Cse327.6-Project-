package com.haatbodol.patterns.observer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * <h2>Pattern 3: Observer Pattern — {@code MarketplaceEventSubject}</h2>
 *
 * <p><strong>GoF Participant:</strong> {@code ConcreteSubject} — maintains a thread-safe
 * {@link CopyOnWriteArrayList} of subscribed {@link MarketplaceObserver}s and broadcasts
 * marketplace domain events ({@code PRICE_DROP}, {@code OFFER_RECEIVED},
 * {@code OFFER_COUNTERED}, {@code OFFER_ACCEPTED}, {@code OFFER_REJECTED},
 * {@code LISTING_MODERATED}).</p>
 *
 * <p>Works seamlessly both as a Spring {@code @Component} (auto-wiring all Spring-managed
 * {@link MarketplaceObserver} beans) and standalone in unit tests via the no-arg constructor
 * or {@link #createDefault()}.</p>
 */
@Component
public class MarketplaceEventSubject implements MarketplaceSubject {

    private static final Logger log = LoggerFactory.getLogger(MarketplaceEventSubject.class);

    private final CopyOnWriteArrayList<MarketplaceObserver> observers = new CopyOnWriteArrayList<>();

    /**
     * Standalone no-arg constructor for unit tests and manual observer registration.
     */
    public MarketplaceEventSubject() {
    }

    /**
     * Spring constructor auto-wiring all registered {@link MarketplaceObserver} beans.
     */
    @Autowired
    public MarketplaceEventSubject(List<MarketplaceObserver> initialObservers) {
        if (initialObservers != null) {
            for (MarketplaceObserver observer : initialObservers) {
                subscribe(observer);
            }
        }
    }

    /**
     * Creates a standalone {@link MarketplaceEventSubject} pre-wired with the default
     * {@link InAppNotificationObserver} and {@link EmailGatewayObserver}.
     */
    public static MarketplaceEventSubject createDefault() {
        MarketplaceEventSubject subject = new MarketplaceEventSubject();
        subject.subscribe(new InAppNotificationObserver());
        subject.subscribe(new EmailGatewayObserver());
        return subject;
    }

    @Override
    public void subscribe(MarketplaceObserver observer) {
        if (observer != null) {
            observers.addIfAbsent(observer);
        }
    }

    @Override
    public void unsubscribe(MarketplaceObserver observer) {
        if (observer != null) {
            observers.remove(observer);
        }
    }

    @Override
    public void notifyObservers(String eventType, Map<String, Object> payload) {
        if (eventType == null || eventType.isBlank()) {
            return;
        }
        Map<String, Object> safePayload = payload != null
                ? Collections.unmodifiableMap(payload)
                : Collections.emptyMap();

        for (MarketplaceObserver observer : observers) {
            try {
                observer.update(eventType, safePayload);
            } catch (Exception ex) {
                log.error("Observer {} failed handling event {}: {}",
                        observer.getClass().getSimpleName(), eventType, ex.getMessage(), ex);
            }
        }
    }

    /**
     * Returns an unmodifiable snapshot of currently subscribed observers.
     */
    public List<MarketplaceObserver> getObservers() {
        return List.copyOf(observers);
    }
}
