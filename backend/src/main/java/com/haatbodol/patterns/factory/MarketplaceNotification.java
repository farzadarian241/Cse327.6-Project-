package com.haatbodol.patterns.factory;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * <h2>Pattern 4: Factory Pattern — {@code MarketplaceNotification}</h2>
 *
 * <p><strong>GoF Participant:</strong> {@code Product} interface — defines the common
 * contract for all typed marketplace notifications instantiated by {@link NotificationFactory}.</p>
 */
public interface MarketplaceNotification {

    Long getUserId();

    Long getListingId();

    String getNotificationType();

    String getDeliveryChannel();

    String getTitle();

    String getMessageBody();

    String getActionUrl();

    /**
     * Converts this notification product into a structured map representation.
     */
    default Map<String, Object> toMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("user_id", getUserId());
        map.put("listing_id", getListingId());
        map.put("notification_type", getNotificationType());
        map.put("delivery_channel", getDeliveryChannel());
        map.put("title", getTitle());
        map.put("message_body", getMessageBody());
        map.put("action_url", getActionUrl());
        return map;
    }
}
