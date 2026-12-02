package com.haatbodol.patterns.factory;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

/**
 * <h2>Pattern 4: Factory Method Pattern — {@code NotificationFactoryRegistry}</h2>
 *
 * <p>Singleton registry mapping canonical marketplace notification event types to their
 * concrete {@link NotificationCreator} implementations (matching the Lecture 12
 * {@code FactoryRegistry} / {@code PizzaFactoryRegistry} pattern).</p>
 */
public final class NotificationFactoryRegistry {

    private static volatile NotificationFactoryRegistry instance;

    private final Map<String, NotificationCreator> creators = new ConcurrentHashMap<>();

    private NotificationFactoryRegistry() {
        registerCreator(NotificationCreator.TYPE_PRICE_DROP, new PriceDropNotificationCreator());
        registerCreator(NotificationCreator.TYPE_OFFER_RECEIVED, new OfferReceivedNotificationCreator());
        registerCreator(NotificationCreator.TYPE_OFFER_COUNTERED, new OfferCounteredNotificationCreator());
        registerCreator(NotificationCreator.TYPE_OFFER_ACCEPTED, new OfferAcceptedNotificationCreator());
        registerCreator(NotificationCreator.TYPE_OFFER_REJECTED, new OfferRejectedNotificationCreator());
        registerCreator(NotificationCreator.TYPE_LISTING_MODERATED, new ModerationNotificationCreator());
    }

    /**
     * Returns the sole {@link NotificationFactoryRegistry} instance.
     */
    public static NotificationFactoryRegistry getInstance() {
        if (instance == null) {
            synchronized (NotificationFactoryRegistry.class) {
                if (instance == null) {
                    instance = new NotificationFactoryRegistry();
                }
            }
        }
        return instance;
    }

    /**
     * Registers or replaces a {@link NotificationCreator} for a normalized event type.
     */
    public void registerCreator(String eventType, NotificationCreator creator) {
        String normalized = NotificationCreator.normalizeType(eventType);
        Objects.requireNonNull(creator, "creator must not be null");
        creators.put(normalized, creator);
    }

    /**
     * Resolves the {@link NotificationCreator} registered for {@code eventType}.
     */
    public NotificationCreator getCreator(String eventType) {
        String normalized = NotificationCreator.normalizeType(eventType);
        NotificationCreator creator = creators.get(normalized);
        if (creator == null) {
            throw new IllegalArgumentException("Unsupported notification type: " + eventType);
        }
        return creator;
    }
}
