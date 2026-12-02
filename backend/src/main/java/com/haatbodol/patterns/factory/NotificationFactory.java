package com.haatbodol.patterns.factory;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * <h2>Pattern 4: Factory Method Pattern — {@code NotificationFactory}</h2>
 *
 * <p>Convenience entry point delegating to {@link NotificationFactoryRegistry} and the
 * polymorphic {@link NotificationCreator} hierarchy (with zero {@code switch} instantiation
 * logic here).</p>
 */
public final class NotificationFactory {

    public static final String TYPE_PRICE_DROP = NotificationCreator.TYPE_PRICE_DROP;
    public static final String TYPE_PRICE_DROPPED = NotificationCreator.TYPE_PRICE_DROPPED;
    public static final String TYPE_OFFER_RECEIVED = NotificationCreator.TYPE_OFFER_RECEIVED;
    public static final String TYPE_OFFER_COUNTERED = NotificationCreator.TYPE_OFFER_COUNTERED;
    public static final String TYPE_OFFER_ACCEPTED = NotificationCreator.TYPE_OFFER_ACCEPTED;
    public static final String TYPE_OFFER_REJECTED = NotificationCreator.TYPE_OFFER_REJECTED;
    public static final String TYPE_LISTING_MODERATED = NotificationCreator.TYPE_LISTING_MODERATED;

    private NotificationFactory() {
    }

    /**
     * Normalizes supported event/notification type names (e.g., {@code PRICE_DROPPED} &rarr; {@code PRICE_DROP}).
     */
    public static String normalizeType(String rawType) {
        return NotificationCreator.normalizeType(rawType);
    }

    /**
     * Creates a {@link MarketplaceNotification} via the registered {@link NotificationCreator}
     * for {@code eventType}, reading {@code deliveryChannel} from {@code payload} or defaulting to {@code IN_APP}.
     */
    public static MarketplaceNotification createNotification(String eventType, Map<String, Object> payload) {
        NotificationCreator creator = NotificationFactoryRegistry.getInstance().getCreator(eventType);
        return creator.createNotification(payload);
    }

    /**
     * Creates a {@link MarketplaceNotification} via the registered {@link NotificationCreator}
     * for {@code eventType} and explicit {@code deliveryChannel}.
     */
    public static MarketplaceNotification createNotification(
            String eventType,
            Map<String, Object> payload,
            String deliveryChannel
    ) {
        NotificationCreator creator = NotificationFactoryRegistry.getInstance().getCreator(eventType);
        return creator.createNotification(payload, deliveryChannel);
    }

    public static MarketplaceNotification createOfferAcceptedNotification(
            long userId,
            Long listingId,
            Long sessionId,
            String listingTitle,
            double agreedPrice
    ) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("userId", userId);
        if (listingId != null) {
            payload.put("listingId", listingId);
        }
        if (sessionId != null) {
            payload.put("sessionId", sessionId);
        }
        payload.put("listingTitle", (listingTitle != null && !listingTitle.isBlank()) ? listingTitle : "the item");
        payload.put("agreedPrice", agreedPrice);
        return NotificationFactoryRegistry.getInstance()
                .getCreator(TYPE_OFFER_ACCEPTED)
                .createNotification(payload, "IN_APP");
    }
}
