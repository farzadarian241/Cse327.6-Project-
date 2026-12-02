package com.haatbodol.patterns.factory;

import java.util.Map;

/**
 * <h2>Pattern 4: Factory Method Pattern — {@code PriceDropNotificationCreator}</h2>
 *
 * <p><strong>GoF Participant:</strong> {@code ConcreteCreator} — instantiates
 * {@link PriceDropNotification} products for {@code PRICE_DROP} alerts.</p>
 */
public class PriceDropNotificationCreator extends NotificationCreator {

    @Override
    public MarketplaceNotification factoryMethod(Map<String, Object> payload, String deliveryChannel) {
        Long userId = extractUserId(payload);
        Long listingId = extractListingId(payload);
        String listingTitle = extractListingTitle(payload, listingId);

        Double oldPrice = toDouble(firstValue(payload, "oldPrice", "old_price", "previousPrice", "previous_price"));
        Double newPrice = toDouble(firstValue(payload, "newPrice", "new_price", "currentAskingPrice", "current_asking_price"));
        Double dropPct = toDouble(firstValue(payload, "dropPercentage", "drop_percentage"));
        boolean halted = Boolean.TRUE.equals(firstValue(payload, "halted", "is_halted", "isHalted"));

        double effectivePct = (dropPct != null && dropPct > 0.0) ? dropPct : 5.0;
        String title = "Auto-Drop Price Alert (" + formatPercent(effectivePct) + "% Off)";

        StringBuilder body = new StringBuilder();
        if (oldPrice != null && newPrice != null) {
            body.append(String.format("\"%s\" dropped from %s to %s.",
                    listingTitle, formatTaka(oldPrice), formatTaka(newPrice)));
        } else if (newPrice != null) {
            body.append(String.format("\"%s\" dropped in price to %s.", listingTitle, formatTaka(newPrice)));
        } else {
            body.append(String.format("An item on your watchlist (\"%s\") just dropped in price.", listingTitle));
        }
        if (halted) {
            body.append(" Minimum reserve floor reached.");
        } else {
            body.append(" View listing before someone else grabs it!");
        }

        String actionUrl = listingId != null ? "/listings/" + listingId : "/listings";
        return new PriceDropNotification(userId, listingId, deliveryChannel, title, body.toString(), actionUrl);
    }
}
