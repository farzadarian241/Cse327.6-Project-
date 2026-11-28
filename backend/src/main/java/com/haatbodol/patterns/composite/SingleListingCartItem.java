package com.haatbodol.patterns.composite;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * <h2>Pattern 9: Composite Pattern — {@code SingleListingCartItem}</h2>
 *
 * <p><strong>GoF Participant:</strong> {@code Leaf} — represents a single pre-owned listing
 * inside a buyer's shopping cart or bundle. Leaves have no child components and report exact
 * item-level pricing (using {@code agreed_price} when linked to an accepted negotiation session,
 * otherwise {@code current_asking_price}).</p>
 */
public class SingleListingCartItem implements CartComponent {

    private final long listingId;
    private final Long sellerId;
    private final String sellerName;
    private final String title;
    private final String category;
    private final String pickupLocation;
    private final double originalPrice;
    private final double effectivePrice;
    private final Long sessionId;

    public SingleListingCartItem(
            long listingId,
            Long sellerId,
            String sellerName,
            String title,
            String category,
            String pickupLocation,
            double originalPrice,
            double effectivePrice,
            Long sessionId
    ) {
        this.listingId = listingId;
        this.sellerId = sellerId;
        this.sellerName = sellerName != null && !sellerName.isBlank() ? sellerName.trim() : "Campus Seller";
        this.title = title != null && !title.isBlank() ? title.trim() : "Listing #" + listingId;
        this.category = category;
        this.pickupLocation = pickupLocation;
        this.effectivePrice = sanitizeAmount(effectivePrice);
        double sanitizedOriginal = sanitizeAmount(originalPrice);
        this.originalPrice = Math.max(sanitizedOriginal, this.effectivePrice);
        this.sessionId = sessionId;
    }

    /**
     * Builds a {@link SingleListingCartItem} from a {@code CartController} row map.
     *
     * @param row cart item map produced by {@code CartController}
     * @return leaf {@link SingleListingCartItem}
     */
    public static SingleListingCartItem fromCartRow(Map<String, Object> row) {
        if (row == null) {
            throw new IllegalArgumentException("Cart row cannot be null.");
        }
        Long listingIdVal = toLong(firstNonNull(row, "listing_id", "listingId"));
        if (listingIdVal == null || listingIdVal <= 0L) {
            throw new IllegalArgumentException("Cart row must contain a valid listing_id.");
        }

        Long sellerIdVal = toLong(firstNonNull(row, "seller_id", "sellerId"));
        String sellerNameVal = toStr(firstNonNull(row, "seller_name", "sellerName"));
        String titleVal = toStr(firstNonNull(row, "title", "listing_title", "listingTitle"));
        String categoryVal = toStr(firstNonNull(row, "category", "listing_category", "listingCategory"));
        String locationVal = toStr(firstNonNull(row, "pickup_location", "pickupLocation"));
        Long sessionIdVal = toLong(firstNonNull(row, "session_id", "sessionId"));

        Double agreedPrice = toDouble(firstNonNull(row, "agreed_price", "agreedPrice"));
        Double askingPrice = toDouble(firstNonNull(row, "current_asking_price", "currentAskingPrice", "price"));
        Double origPrice = toDouble(firstNonNull(row, "original_price", "originalPrice"));

        double effective = agreedPrice != null
                ? agreedPrice
                : (askingPrice != null ? askingPrice : 0.0);
        double original = origPrice != null ? origPrice : effective;

        return new SingleListingCartItem(
                listingIdVal,
                sellerIdVal,
                sellerNameVal,
                titleVal,
                categoryVal,
                locationVal,
                original,
                effective,
                sessionIdVal
        );
    }

    public long getListingId() {
        return listingId;
    }

    public Long getSellerId() {
        return sellerId;
    }

    public String getSellerName() {
        return sellerName;
    }

    public String getCategory() {
        return category;
    }

    public String getPickupLocation() {
        return pickupLocation;
    }

    public Long getSessionId() {
        return sessionId;
    }

    public boolean isNegotiatedOffer() {
        return sessionId != null;
    }

    @Override
    public String getTitle() {
        return title;
    }

    @Override
    public double getEffectivePrice() {
        return effectivePrice;
    }

    @Override
    public double getOriginalPrice() {
        return originalPrice;
    }

    @Override
    public int getItemCount() {
        return 1;
    }

    @Override
    public List<Long> getListingIds() {
        return List.of(listingId);
    }

    @Override
    public Map<String, Object> toSummaryMap() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("node_type", "ITEM");
        map.put("listing_id", listingId);
        map.put("seller_id", sellerId);
        map.put("seller_name", sellerName);
        map.put("title", title);
        map.put("category", category);
        map.put("pickup_location", pickupLocation);
        map.put("session_id", sessionId);
        map.put("is_negotiated", isNegotiatedOffer());
        map.put("original_price", originalPrice);
        map.put("effective_price", effectivePrice);
        map.put("savings", getTotalSavings());
        return map;
    }

    private static double sanitizeAmount(double amount) {
        if (Double.isNaN(amount) || Double.isInfinite(amount) || amount < 0.0) {
            return 0.0;
        }
        return Math.round(amount * 100.0) / 100.0;
    }

    private static Object firstNonNull(Map<String, Object> map, String... keys) {
        for (String key : keys) {
            if (map.containsKey(key) && map.get(key) != null) {
                return map.get(key);
            }
        }
        return null;
    }

    private static String toStr(Object val) {
        return val != null ? val.toString() : null;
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
