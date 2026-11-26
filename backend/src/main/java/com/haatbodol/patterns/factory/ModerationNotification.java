package com.haatbodol.patterns.factory;

/**
 * Concrete {@link MarketplaceNotification} product for administrative moderation actions
 * ({@code LISTING_MODERATED}).
 */
public class ModerationNotification extends AbstractMarketplaceNotification {

    public ModerationNotification(
            Long userId,
            Long listingId,
            String deliveryChannel,
            String title,
            String messageBody,
            String actionUrl
    ) {
        super(userId, listingId, NotificationFactory.TYPE_LISTING_MODERATED, deliveryChannel, title, messageBody, actionUrl);
    }
}
