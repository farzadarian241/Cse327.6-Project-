package com.haatbodol.patterns.factory;

/**
 * Concrete {@link MarketplaceNotification} product for Auto-Drop Dutch Auction price reductions.
 */
public class PriceDropNotification extends AbstractMarketplaceNotification {

    public PriceDropNotification(
            Long userId,
            Long listingId,
            String deliveryChannel,
            String title,
            String messageBody,
            String actionUrl
    ) {
        super(userId, listingId, NotificationFactory.TYPE_PRICE_DROP, deliveryChannel, title, messageBody, actionUrl);
    }
}
