package com.haatbodol.patterns.factory;

import java.util.Map;

/**
 * <h2>Pattern 4: Factory Method Pattern — {@code OfferReceivedNotificationCreator}</h2>
 *
 * <p><strong>GoF Participant:</strong> {@code ConcreteCreator} — instantiates
 * {@link OfferNotification} products for {@code OFFER_RECEIVED} events.</p>
 */
public class OfferReceivedNotificationCreator extends NotificationCreator {

    @Override
    public MarketplaceNotification factoryMethod(Map<String, Object> payload, String deliveryChannel) {
        Long userId = extractUserId(payload);
        Long listingId = extractListingId(payload);
        String listingTitle = extractListingTitle(payload, listingId);

        Double offerAmount = toDouble(firstValue(payload,
                "offerAmount", "offer_amount", "currentOfferAmount", "current_offer_amount"));
        String buyerName = defaultIfBlank(
                firstNonBlank(payload, "buyerName", "buyer_name", "actorName", "senderName"),
                "A buyer"
        );
        String title = offerAmount != null
                ? "New Offer Received (" + formatTaka(offerAmount) + ")"
                : "New Offer Received";
        String body = offerAmount != null
                ? String.format("%s placed an offer of %s on \"%s\".", buyerName, formatTaka(offerAmount), listingTitle)
                : String.format("%s placed a new offer on \"%s\".", buyerName, listingTitle);

        return new OfferNotification(userId, listingId, TYPE_OFFER_RECEIVED, deliveryChannel, title, body, "/dashboard");
    }
}
