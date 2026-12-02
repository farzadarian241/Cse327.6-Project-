package com.haatbodol.patterns.factory;

import java.util.Map;

/**
 * <h2>Pattern 4: Factory Method Pattern — {@code OfferCounteredNotificationCreator}</h2>
 *
 * <p><strong>GoF Participant:</strong> {@code ConcreteCreator} — instantiates
 * {@link OfferNotification} products for {@code OFFER_COUNTERED} events.</p>
 */
public class OfferCounteredNotificationCreator extends NotificationCreator {

    @Override
    public MarketplaceNotification factoryMethod(Map<String, Object> payload, String deliveryChannel) {
        Long userId = extractUserId(payload);
        Long listingId = extractListingId(payload);
        String listingTitle = extractListingTitle(payload, listingId);

        Double offerAmount = toDouble(firstValue(payload,
                "offerAmount", "offer_amount", "currentOfferAmount", "current_offer_amount"));
        Integer round = toInteger(firstValue(payload, "roundNumber", "round_number", "roundCount", "round_count"));
        String actorName = defaultIfBlank(
                firstNonBlank(payload, "actorName", "senderName", "sellerName", "buyerName"),
                "The other party"
        );
        String title = round != null
                ? "Counter-Offer Received (Round " + round + "/3)"
                : "Counter-Offer Received";
        String body = offerAmount != null
                ? String.format("%s countered with %s for \"%s\".", actorName, formatTaka(offerAmount), listingTitle)
                : String.format("%s sent a counter-offer for \"%s\".", actorName, listingTitle);

        return new OfferNotification(userId, listingId, TYPE_OFFER_COUNTERED, deliveryChannel, title, body, "/dashboard");
    }
}
