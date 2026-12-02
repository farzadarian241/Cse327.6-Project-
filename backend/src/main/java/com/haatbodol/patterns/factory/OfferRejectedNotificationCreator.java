package com.haatbodol.patterns.factory;

import java.util.Map;

/**
 * <h2>Pattern 4: Factory Method Pattern — {@code OfferRejectedNotificationCreator}</h2>
 *
 * <p><strong>GoF Participant:</strong> {@code ConcreteCreator} — instantiates
 * {@link OfferNotification} products for {@code OFFER_REJECTED} events.</p>
 */
public class OfferRejectedNotificationCreator extends NotificationCreator {

    @Override
    public MarketplaceNotification factoryMethod(Map<String, Object> payload, String deliveryChannel) {
        Long userId = extractUserId(payload);
        Long listingId = extractListingId(payload);
        String listingTitle = extractListingTitle(payload, listingId);

        Double offerAmount = toDouble(firstValue(payload,
                "offerAmount", "offer_amount", "currentOfferAmount", "current_offer_amount"));
        String reason = firstNonBlank(payload, "reason", "message");
        String title = "Offer Declined";

        StringBuilder body = new StringBuilder();
        if (offerAmount != null) {
            body.append(String.format("The offer of %s for \"%s\" was declined", formatTaka(offerAmount), listingTitle));
        } else {
            body.append(String.format("The offer for \"%s\" was declined", listingTitle));
        }
        if (reason != null) {
            body.append(": ").append(reason);
        } else {
            body.append(".");
        }
        String actionUrl = listingId != null ? "/listings/" + listingId : "/dashboard";

        return new OfferNotification(userId, listingId, TYPE_OFFER_REJECTED, deliveryChannel, title, body.toString(), actionUrl);
    }
}
