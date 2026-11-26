package com.haatbodol.patterns.factory;

/**
 * Concrete {@link MarketplaceNotification} product for bargaining round updates
 * ({@code OFFER_RECEIVED}, {@code OFFER_COUNTERED}, {@code OFFER_REJECTED}).
 */
public class OfferNotification extends AbstractMarketplaceNotification {

    public OfferNotification(
            Long userId,
            Long listingId,
            String notificationType,
            String deliveryChannel,
            String title,
            String messageBody,
            String actionUrl
    ) {
        super(userId, listingId, notificationType, deliveryChannel, title, messageBody, actionUrl);
    }
}
