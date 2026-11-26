package com.haatbodol.patterns.factory;

/**
 * Concrete {@link MarketplaceNotification} product for accepted offers and locked deals
 * ({@code OFFER_ACCEPTED}), linking directly to the unlocked Direct Chat thread.
 */
public class DealLockedNotification extends AbstractMarketplaceNotification {

    public DealLockedNotification(
            Long userId,
            Long listingId,
            String deliveryChannel,
            String title,
            String messageBody,
            String actionUrl
    ) {
        super(userId, listingId, NotificationFactory.TYPE_OFFER_ACCEPTED, deliveryChannel, title, messageBody, actionUrl);
    }
}
