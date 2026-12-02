package com.haatbodol.patterns.factory;

import java.util.Map;

/**
 * <h2>Pattern 4: Factory Method Pattern — {@code ModerationNotificationCreator}</h2>
 *
 * <p><strong>GoF Participant:</strong> {@code ConcreteCreator} — instantiates
 * {@link ModerationNotification} products for {@code LISTING_MODERATED} events.</p>
 */
public class ModerationNotificationCreator extends NotificationCreator {

    @Override
    public MarketplaceNotification factoryMethod(Map<String, Object> payload, String deliveryChannel) {
        Long userId = extractUserId(payload);
        Long listingId = extractListingId(payload);
        String listingTitle = extractListingTitle(payload, listingId);

        String reason = firstNonBlank(payload, "reason", "details");
        String title = "Listing Removed by Moderation";
        String body = reason != null
                ? String.format("Your listing \"%s\" was hidden by an administrator. Reason: %s", listingTitle, reason)
                : String.format("Your listing \"%s\" was hidden by an administrator during moderation review.", listingTitle);

        return new ModerationNotification(userId, listingId, deliveryChannel, title, body, "/dashboard");
    }
}
