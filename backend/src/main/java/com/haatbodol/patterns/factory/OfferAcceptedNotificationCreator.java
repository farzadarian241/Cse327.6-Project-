package com.haatbodol.patterns.factory;

import java.util.Map;

/**
 * <h2>Pattern 4: Factory Method Pattern — {@code OfferAcceptedNotificationCreator}</h2>
 *
 * <p><strong>GoF Participant:</strong> {@code ConcreteCreator} — instantiates
 * {@link DealLockedNotification} products for {@code OFFER_ACCEPTED} events.</p>
 */
public class OfferAcceptedNotificationCreator extends NotificationCreator {

    @Override
    public MarketplaceNotification factoryMethod(Map<String, Object> payload, String deliveryChannel) {
        Long userId = extractUserId(payload);
        Long listingId = extractListingId(payload);
        Long sessionId = extractSessionId(payload);
        String listingTitle = extractListingTitle(payload, listingId);

        Double agreedPrice = toDouble(firstValue(payload,
                "agreedPrice", "agreed_price", "finalAgreedPrice", "final_agreed_price",
                "offerAmount", "offer_amount", "currentOfferAmount", "current_offer_amount"));
        String title = agreedPrice != null
                ? "Offer Accepted (" + formatTaka(agreedPrice) + ")"
                : "Offer Accepted — Deal Locked!";
        String body = agreedPrice != null
                ? String.format("Your deal for \"%s\" at %s is locked! Direct Chat and contact details are now unlocked.",
                        listingTitle, formatTaka(agreedPrice))
                : String.format("Your deal for \"%s\" is locked! Direct Chat and contact details are now unlocked.",
                        listingTitle);
        String actionUrl = sessionId != null ? "/dashboard/messages/" + sessionId : "/dashboard";

        return new DealLockedNotification(userId, listingId, deliveryChannel, title, body, actionUrl);
    }
}
