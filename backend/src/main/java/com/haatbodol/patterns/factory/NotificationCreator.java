package com.haatbodol.patterns.factory;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.Map;

/**
 * <h2>Pattern 4: Factory Method Pattern — {@code NotificationCreator}</h2>
 *
 * <p><strong>GoF Participant:</strong> {@code Creator} (Abstract Factory Creator) —
 * declares the abstract {@link #factoryMethod(Map, String)} overridden by concrete creator
 * subclasses to instantiate specific {@link MarketplaceNotification} products, while also
 * providing shared creation flow and payload-parsing helpers.</p>
 */
public abstract class NotificationCreator {

    public static final String TYPE_PRICE_DROP = "PRICE_DROP";
    public static final String TYPE_PRICE_DROPPED = "PRICE_DROPPED";
    public static final String TYPE_OFFER_RECEIVED = "OFFER_RECEIVED";
    public static final String TYPE_OFFER_COUNTERED = "OFFER_COUNTERED";
    public static final String TYPE_OFFER_ACCEPTED = "OFFER_ACCEPTED";
    public static final String TYPE_OFFER_REJECTED = "OFFER_REJECTED";
    public static final String TYPE_LISTING_MODERATED = "LISTING_MODERATED";

    /**
     * GoF Factory Method overridden by each concrete creator subclass to instantiate
     * its corresponding {@link MarketplaceNotification} product.
     *
     * @param payload         structured notification metadata map
     * @param deliveryChannel normalized delivery channel ({@code IN_APP} or {@code EMAIL})
     * @return concrete {@link MarketplaceNotification} product
     */
    public abstract MarketplaceNotification factoryMethod(Map<String, Object> payload, String deliveryChannel);

    /**
     * Template creator operation delegating instantiation to {@link #factoryMethod(Map, String)},
     * resolving {@code deliveryChannel} from the payload or defaulting to {@code IN_APP}.
     */
    public MarketplaceNotification createNotification(Map<String, Object> payload) {
        String channel = payload != null
                ? firstNonBlank(payload, "deliveryChannel", "delivery_channel")
                : null;
        return createNotification(payload, channel);
    }

    /**
     * Template creator operation normalizing inputs and delegating instantiation to
     * {@link #factoryMethod(Map, String)}.
     */
    public MarketplaceNotification createNotification(Map<String, Object> payload, String deliveryChannel) {
        Map<String, Object> safePayload = payload != null ? payload : Map.of();
        String safeChannel = normalizeChannel(deliveryChannel);
        return factoryMethod(safePayload, safeChannel);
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

    protected static String normalizeChannel(String deliveryChannel) {
        return "EMAIL".equalsIgnoreCase(deliveryChannel) ? "EMAIL" : "IN_APP";
    }

    protected static Long extractUserId(Map<String, Object> data) {
        return toLong(firstValue(data, "userId", "user_id", "recipientId", "recipient_id"));
    }

    protected static Long extractListingId(Map<String, Object> data) {
        return toLong(firstValue(data, "listingId", "listing_id"));
    }

    protected static Long extractSessionId(Map<String, Object> data) {
        return toLong(firstValue(data, "sessionId", "session_id"));
    }

    protected static String extractListingTitle(Map<String, Object> data, Long listingId) {
        return defaultIfBlank(
                firstNonBlank(data, "listingTitle", "listing_title", "title"),
                listingId != null ? "Listing #" + listingId : "Marketplace Item"
        );
    }

    protected static String formatTaka(double amount) {
        NumberFormat nf = NumberFormat.getNumberInstance(Locale.US);
        nf.setMaximumFractionDigits(2);
        return "\u09F3" + nf.format(amount);
    }

    protected static String formatPercent(double pct) {
        if (Math.abs(pct - Math.rint(pct)) < 1e-9) {
            return String.valueOf(Math.round(pct));
        }
        return BigDecimal.valueOf(pct).stripTrailingZeros().toPlainString();
    }

    protected static Object firstValue(Map<String, Object> map, String... keys) {
        for (String key : keys) {
            if (map.containsKey(key) && map.get(key) != null) {
                return map.get(key);
            }
        }
        return null;
    }

    protected static String firstNonBlank(Map<String, Object> map, String... keys) {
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

    protected static String defaultIfBlank(String value, String fallback) {
        return (value != null && !value.isBlank()) ? value.trim() : fallback;
    }

    protected static Long toLong(Object val) {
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

    protected static Integer toInteger(Object val) {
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

    protected static Double toDouble(Object val) {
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
