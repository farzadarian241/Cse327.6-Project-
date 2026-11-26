package com.haatbodol.patterns.factory;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.Map;

/**
 * <h2>Pattern 4: Factory Pattern — {@code NotificationFactory}</h2>
 *
 * <p><strong>GoF Participant:</strong> {@code Creator / Factory} — centralizes instantiation
 * of strongly typed {@link MarketplaceNotification} products with standardized English titles,
 * message templates, delivery channels, and valid Next.js deep-link {@code actionUrl}s.</p>
 *
 * <p>Supported notification types:
 * {@code PRICE_DROP} (alias {@code PRICE_DROPPED}), {@code OFFER_RECEIVED},
 * {@code OFFER_COUNTERED}, {@code OFFER_ACCEPTED}, {@code OFFER_REJECTED}, and
 * {@code LISTING_MODERATED}.</p>
 */
public final class NotificationFactory {

    public static final String TYPE_PRICE_DROP = "PRICE_DROP";
    public static final String TYPE_PRICE_DROPPED = "PRICE_DROPPED";
    public static final String TYPE_OFFER_RECEIVED = "OFFER_RECEIVED";
    public static final String TYPE_OFFER_COUNTERED = "OFFER_COUNTERED";
    public static final String TYPE_OFFER_ACCEPTED = "OFFER_ACCEPTED";
    public static final String TYPE_OFFER_REJECTED = "OFFER_REJECTED";
    public static final String TYPE_LISTING_MODERATED = "LISTING_MODERATED";

    private NotificationFactory() {
    }

    /**
     * Normalizes supported event/notification type names (e.g., {@code PRICE_DROPPED} &rarr; {@code PRICE_DROP}).
     */
    public static String normalizeType(String rawType) {
        if (rawType == null || rawType.isBlank()) {
            throw new IllegalArgumentException("Notification type must not be null or blank.");
        }
        String upper = rawType.trim().toUpperCase(Locale.ROOT);
        if (TYPE_PRICE_DROPPED.equals(upper)) {
            return TYPE_PRICE_DROP;
        }
        return upper;
    }

    /**
     * Creates a {@link MarketplaceNotification} from a generic event type and payload map,
     * reading {@code deliveryChannel} from the payload or defaulting to {@code IN_APP}.
     */
    public static MarketplaceNotification createNotification(String eventType, Map<String, Object> payload) {
        String channel = payload != null
                ? firstNonBlank(payload, "deliveryChannel", "delivery_channel")
                : null;
        return createNotification(eventType, payload, channel != null ? channel : "IN_APP");
    }

    /**
     * Creates a {@link MarketplaceNotification} for the specified event type, payload map,
     * and explicit delivery channel ({@code IN_APP} or {@code EMAIL}).
     */
    public static MarketplaceNotification createNotification(
            String eventType,
            Map<String, Object> payload,
            String deliveryChannel
    ) {
        String normalizedType = normalizeType(eventType);
        Map<String, Object> data = payload != null ? payload : Map.of();

        Long userId = toLong(firstValue(data, "userId", "user_id", "recipientId", "recipient_id"));
        Long listingId = toLong(firstValue(data, "listingId", "listing_id"));
        Long sessionId = toLong(firstValue(data, "sessionId", "session_id"));
        String listingTitle = defaultIfBlank(
                firstNonBlank(data, "listingTitle", "listing_title", "title"),
                listingId != null ? "Listing #" + listingId : "Marketplace Item"
        );
        String channel = "EMAIL".equalsIgnoreCase(deliveryChannel) ? "EMAIL" : "IN_APP";

        return switch (normalizedType) {
            case TYPE_PRICE_DROP -> buildPriceDrop(userId, listingId, listingTitle, data, channel);
            case TYPE_OFFER_RECEIVED -> buildOfferReceived(userId, listingId, listingTitle, data, channel);
            case TYPE_OFFER_COUNTERED -> buildOfferCountered(userId, listingId, listingTitle, data, channel);
            case TYPE_OFFER_ACCEPTED -> buildOfferAccepted(userId, listingId, sessionId, listingTitle, data, channel);
            case TYPE_OFFER_REJECTED -> buildOfferRejected(userId, listingId, listingTitle, data, channel);
            case TYPE_LISTING_MODERATED -> buildListingModerated(userId, listingId, listingTitle, data, channel);
            default -> throw new IllegalArgumentException("Unsupported notification type: " + eventType);
        };
    }

    public static MarketplaceNotification createPriceDropNotification(
            long userId,
            long listingId,
            String listingTitle,
            double oldPrice,
            double newPrice,
            double dropPercentage
    ) {
        String safeTitle = defaultIfBlank(listingTitle, "Listing #" + listingId);
        double pct = dropPercentage > 0 ? dropPercentage : 5.0;
        String title = "Auto-Drop Price Alert (" + formatPercent(pct) + "% Off)";
        String body = String.format(
                "\"%s\" dropped from %s to %s. Grab it before it's sold!",
                safeTitle,
                formatTaka(oldPrice),
                formatTaka(newPrice)
        );
        return new PriceDropNotification(userId, listingId, "IN_APP", title, body, "/listings/" + listingId);
    }

    public static MarketplaceNotification createOfferReceivedNotification(
            long userId,
            Long listingId,
            String listingTitle,
            double offerAmount,
            String buyerName
    ) {
        String safeTitle = defaultIfBlank(listingTitle, "your listing");
        String actor = defaultIfBlank(buyerName, "A buyer");
        String title = "New Offer Received (" + formatTaka(offerAmount) + ")";
        String body = String.format(
                "%s placed an offer of %s on \"%s\".",
                actor,
                formatTaka(offerAmount),
                safeTitle
        );
        return new OfferNotification(userId, listingId, TYPE_OFFER_RECEIVED, "IN_APP", title, body, "/dashboard");
    }

    public static MarketplaceNotification createOfferCounteredNotification(
            long userId,
            Long listingId,
            String listingTitle,
            double offerAmount,
            int roundNumber,
            String actorName
    ) {
        String safeTitle = defaultIfBlank(listingTitle, "your listing");
        String actor = defaultIfBlank(actorName, "The counterparty");
        String title = "Counter-Offer Received (Round " + Math.max(1, roundNumber) + "/3)";
        String body = String.format(
                "%s countered with %s for \"%s\".",
                actor,
                formatTaka(offerAmount),
                safeTitle
        );
        return new OfferNotification(userId, listingId, TYPE_OFFER_COUNTERED, "IN_APP", title, body, "/dashboard");
    }

    public static MarketplaceNotification createOfferAcceptedNotification(
            long userId,
            Long listingId,
            Long sessionId,
            String listingTitle,
            double agreedPrice
    ) {
        String safeTitle = defaultIfBlank(listingTitle, "the item");
        String title = "Offer Accepted — Deal Locked!";
        String body = String.format(
                "Your deal for \"%s\" at %s is locked! Direct Chat and contact details are now unlocked.",
                safeTitle,
                formatTaka(agreedPrice)
        );
        String actionUrl = sessionId != null ? "/dashboard/messages/" + sessionId : "/dashboard";
        return new DealLockedNotification(userId, listingId, "IN_APP", title, body, actionUrl);
    }

    public static MarketplaceNotification createOfferRejectedNotification(
            long userId,
            Long listingId,
            String listingTitle,
            double offerAmount,
            String reason
    ) {
        String safeTitle = defaultIfBlank(listingTitle, "the listing");
        String title = "Offer Declined";
        String body;
        if (reason != null && !reason.isBlank()) {
            body = String.format("Your offer of %s on \"%s\" was declined: %s",
                    formatTaka(offerAmount), safeTitle, reason.trim());
        } else {
            body = String.format("Your offer of %s on \"%s\" was declined.",
                    formatTaka(offerAmount), safeTitle);
        }
        String actionUrl = listingId != null ? "/listings/" + listingId : "/dashboard";
        return new OfferNotification(userId, listingId, TYPE_OFFER_REJECTED, "IN_APP", title, body, actionUrl);
    }

    public static MarketplaceNotification createListingModeratedNotification(
            long userId,
            Long listingId,
            String listingTitle,
            String reason
    ) {
        String safeTitle = defaultIfBlank(listingTitle, "your listing");
        String title = "Listing Removed by Moderation";
        String body = (reason != null && !reason.isBlank())
                ? String.format("Your listing \"%s\" was hidden by an administrator. Reason: %s", safeTitle, reason.trim())
                : String.format("Your listing \"%s\" was hidden by an administrator for policy review.", safeTitle);
        return new ModerationNotification(userId, listingId, "IN_APP", title, body, "/dashboard");
    }

    private static MarketplaceNotification buildPriceDrop(
            Long userId,
            Long listingId,
            String listingTitle,
            Map<String, Object> data,
            String channel
    ) {
        Double oldPrice = toDouble(firstValue(data, "oldPrice", "old_price", "previousPrice", "previous_price"));
        Double newPrice = toDouble(firstValue(data, "newPrice", "new_price", "currentAskingPrice", "current_asking_price"));
        Double dropPct = toDouble(firstValue(data, "dropPercentage", "drop_percentage"));
        boolean halted = Boolean.TRUE.equals(firstValue(data, "halted", "is_halted", "isHalted"));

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
        return new PriceDropNotification(userId, listingId, channel, title, body.toString(), actionUrl);
    }

    private static MarketplaceNotification buildOfferReceived(
            Long userId,
            Long listingId,
            String listingTitle,
            Map<String, Object> data,
            String channel
    ) {
        Double offerAmount = toDouble(firstValue(data,
                "offerAmount", "offer_amount", "currentOfferAmount", "current_offer_amount"));
        String buyerName = defaultIfBlank(
                firstNonBlank(data, "buyerName", "buyer_name", "actorName", "senderName"),
                "A buyer"
        );
        String title = offerAmount != null
                ? "New Offer Received (" + formatTaka(offerAmount) + ")"
                : "New Offer Received";
        String body = offerAmount != null
                ? String.format("%s placed an offer of %s on \"%s\".", buyerName, formatTaka(offerAmount), listingTitle)
                : String.format("%s placed a new offer on \"%s\".", buyerName, listingTitle);
        return new OfferNotification(userId, listingId, TYPE_OFFER_RECEIVED, channel, title, body, "/dashboard");
    }

    private static MarketplaceNotification buildOfferCountered(
            Long userId,
            Long listingId,
            String listingTitle,
            Map<String, Object> data,
            String channel
    ) {
        Double offerAmount = toDouble(firstValue(data,
                "offerAmount", "offer_amount", "currentOfferAmount", "current_offer_amount"));
        Integer round = toInteger(firstValue(data, "roundNumber", "round_number", "roundCount", "round_count"));
        String actorName = defaultIfBlank(
                firstNonBlank(data, "actorName", "senderName", "sellerName", "buyerName"),
                "The other party"
        );
        String title = round != null
                ? "Counter-Offer Received (Round " + round + "/3)"
                : "Counter-Offer Received";
        String body = offerAmount != null
                ? String.format("%s countered with %s for \"%s\".", actorName, formatTaka(offerAmount), listingTitle)
                : String.format("%s sent a counter-offer for \"%s\".", actorName, listingTitle);
        return new OfferNotification(userId, listingId, TYPE_OFFER_COUNTERED, channel, title, body, "/dashboard");
    }

    private static MarketplaceNotification buildOfferAccepted(
            Long userId,
            Long listingId,
            Long sessionId,
            String listingTitle,
            Map<String, Object> data,
            String channel
    ) {
        Double agreedPrice = toDouble(firstValue(data,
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
        return new DealLockedNotification(userId, listingId, channel, title, body, actionUrl);
    }

    private static MarketplaceNotification buildOfferRejected(
            Long userId,
            Long listingId,
            String listingTitle,
            Map<String, Object> data,
            String channel
    ) {
        Double offerAmount = toDouble(firstValue(data,
                "offerAmount", "offer_amount", "currentOfferAmount", "current_offer_amount"));
        String reason = firstNonBlank(data, "reason", "message");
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
        return new OfferNotification(userId, listingId, TYPE_OFFER_REJECTED, channel, title, body.toString(), actionUrl);
    }

    private static MarketplaceNotification buildListingModerated(
            Long userId,
            Long listingId,
            String listingTitle,
            Map<String, Object> data,
            String channel
    ) {
        String reason = firstNonBlank(data, "reason", "details");
        String title = "Listing Removed by Moderation";
        String body = reason != null
                ? String.format("Your listing \"%s\" was hidden by an administrator. Reason: %s", listingTitle, reason)
                : String.format("Your listing \"%s\" was hidden by an administrator during moderation review.", listingTitle);
        return new ModerationNotification(userId, listingId, channel, title, body, "/dashboard");
    }

    private static String formatTaka(double amount) {
        NumberFormat nf = NumberFormat.getNumberInstance(Locale.US);
        nf.setMaximumFractionDigits(2);
        return "\u09F3" + nf.format(amount);
    }

    private static String formatPercent(double pct) {
        if (Math.abs(pct - Math.rint(pct)) < 1e-9) {
            return String.valueOf(Math.round(pct));
        }
        return BigDecimal.valueOf(pct).stripTrailingZeros().toPlainString();
    }

    private static Object firstValue(Map<String, Object> map, String... keys) {
        for (String key : keys) {
            if (map.containsKey(key) && map.get(key) != null) {
                return map.get(key);
            }
        }
        return null;
    }

    private static String firstNonBlank(Map<String, Object> map, String... keys) {
        for (String key : keys) {
            Object val = map.get(key);
            if (val != null) {
                String s = val.toString().trim();
                if (!s.isEmpty()) {
                    return s;
                }
            }
        }
        return null;
    }

    private static String defaultIfBlank(String value, String fallback) {
        return (value != null && !value.isBlank()) ? value.trim() : fallback;
    }

    private static Long toLong(Object val) {
        if (val == null) {
            return null;
        }
        if (val instanceof Number num) {
            return num.longValue();
        }
        try {
            return Long.parseLong(val.toString().trim());
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static Integer toInteger(Object val) {
        if (val == null) {
            return null;
        }
        if (val instanceof Number num) {
            return num.intValue();
        }
        try {
            return Integer.parseInt(val.toString().trim());
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static Double toDouble(Object val) {
        if (val == null) {
            return null;
        }
        if (val instanceof Number num) {
            return num.doubleValue();
        }
        try {
            return Double.parseDouble(val.toString().trim());
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
