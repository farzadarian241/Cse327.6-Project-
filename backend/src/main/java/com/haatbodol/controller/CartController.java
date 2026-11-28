package com.haatbodol.controller;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.haatbodol.patterns.composite.CartBundleComposite;
import com.haatbodol.patterns.composite.CartHierarchyAssembler;
import com.haatbodol.patterns.singleton.DatabasePool;
import com.haatbodol.security.AuthenticatedUser;
import com.haatbodol.security.JwtService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * REST Controller for authenticated buyer shopping cart ({@code /api/cart}).
 */
@RestController
@RequestMapping("/api/cart")
public class CartController {

    private static final String CART_ITEMS_SQL = """
            SELECT
                c.cart_item_id,
                c.user_id,
                c.listing_id,
                CAST(c.agreed_price AS DOUBLE) AS agreed_price,
                c.session_id,
                c.added_at,
                p.title,
                p.category,
                CAST(p.original_price AS DOUBLE) AS original_price,
                CAST(p.current_asking_price AS DOUBLE) AS current_asking_price,
                p.item_condition,
                p.pickup_location,
                p.listing_status,
                p.seller_id,
                u.full_name AS seller_name,
                img.image_url
            FROM cart_items c
            INNER JOIN product_listings p ON c.listing_id = p.listing_id
            INNER JOIN users u ON p.seller_id = u.user_id
            LEFT JOIN listing_images img ON p.listing_id = img.listing_id AND img.display_order = 1
            WHERE c.user_id = ?
              AND p.listing_status <> 'HIDDEN'
              AND p.listing_status <> 'SOLD'
            ORDER BY c.added_at DESC, c.cart_item_id DESC
            """;

    private final JwtService jwtService;
    private final ObjectMapper objectMapper;

    public CartController(JwtService jwtService, ObjectMapper objectMapper) {
        this.jwtService = jwtService;
        this.objectMapper = objectMapper;
    }

    /**
     * GET /api/cart
     * Returns the authenticated user's cart items joined with listing, image, seller, and deal session data.
     */
    @GetMapping
    public ResponseEntity<Map<String, Object>> getCart(HttpServletRequest request) {
        AuthenticatedUser actor = jwtService.extractAuthenticatedUser(request);
        if (actor == null) {
            return errorResponse(HttpStatus.UNAUTHORIZED, "Authentication required.");
        }

        try (Connection conn = DatabasePool.getInstance().getConnection()) {
            List<Map<String, Object>> items = fetchCartItems(conn, actor.getUserId());
            return cartResponse(items);
        } catch (Exception ex) {
            return errorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to retrieve cart items.");
        }
    }

    /**
     * POST /api/cart
     * Validates that the listing is AVAILABLE (and not owned by the buyer) or a matched RESERVED deal,
     * then inserts/upserts the item into {@code cart_items}.
     */
    @PostMapping
    public ResponseEntity<Map<String, Object>> addToCart(HttpServletRequest request) {
        AuthenticatedUser actor = jwtService.extractAuthenticatedUser(request);
        if (actor == null) {
            return errorResponse(HttpStatus.UNAUTHORIZED, "Authentication required.");
        }

        Map<String, Object> body;
        try {
            body = readJsonBody(request);
        } catch (IOException ex) {
            return errorResponse(HttpStatus.BAD_REQUEST, "Invalid JSON request body.");
        }
        if (body == null) {
            return errorResponse(HttpStatus.BAD_REQUEST, "listingId is required.");
        }

        Long listingId = toLong(firstValue(body, "listingId", "listing_id"));
        if (listingId == null || listingId <= 0L) {
            return errorResponse(HttpStatus.BAD_REQUEST, "A valid listingId is required.");
        }

        long userId = actor.getUserId();

        try (Connection conn = DatabasePool.getInstance().getConnection()) {
            long sellerId;
            String listingStatus;
            double askingPrice;

            String listingSql = """
                    SELECT
                        seller_id,
                        listing_status,
                        CAST(current_asking_price AS DOUBLE) AS current_asking_price
                    FROM product_listings
                    WHERE listing_id = ?
                    LIMIT 1
                    """;
            try (PreparedStatement ps = conn.prepareStatement(listingSql)) {
                ps.setLong(1, listingId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return errorResponse(HttpStatus.NOT_FOUND, "Listing not found.");
                    }
                    sellerId = rs.getLong("seller_id");
                    listingStatus = rs.getString("listing_status");
                    askingPrice = rs.getDouble("current_asking_price");
                }
            }

            if (sellerId == userId) {
                return errorResponse(HttpStatus.BAD_REQUEST, "You cannot add your own listing to your cart.");
            }

            Long sessionId = null;
            double agreedPrice = askingPrice;

            if ("AVAILABLE".equalsIgnoreCase(listingStatus)) {
                // Direct-buy item at current asking price
                agreedPrice = askingPrice;
            } else if ("RESERVED".equalsIgnoreCase(listingStatus)) {
                String matchedSql = """
                        SELECT session_id, CAST(current_offer_amount AS DOUBLE) AS current_offer_amount
                        FROM negotiation_sessions
                        WHERE listing_id = ? AND buyer_id = ? AND session_status = 'ACCEPTED'
                        ORDER BY session_id DESC
                        LIMIT 1
                        """;
                try (PreparedStatement ps = conn.prepareStatement(matchedSql)) {
                    ps.setLong(1, listingId);
                    ps.setLong(2, userId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            return errorResponse(
                                    HttpStatus.CONFLICT,
                                    "This listing is currently reserved for another buyer."
                            );
                        }
                        sessionId = rs.getLong("session_id");
                        agreedPrice = rs.getDouble("current_offer_amount");
                    }
                }
            } else {
                return errorResponse(
                        HttpStatus.CONFLICT,
                        "This listing is not available for purchase (" + listingStatus + ")."
                );
            }

            String upsertSql = """
                    INSERT INTO cart_items (user_id, listing_id, agreed_price, session_id, added_at)
                    VALUES (?, ?, ?, ?, NOW())
                    ON DUPLICATE KEY UPDATE
                        agreed_price = VALUES(agreed_price),
                        session_id = VALUES(session_id)
                    """;
            try (PreparedStatement ps = conn.prepareStatement(upsertSql)) {
                ps.setLong(1, userId);
                ps.setLong(2, listingId);
                ps.setDouble(3, agreedPrice);
                if (sessionId != null) {
                    ps.setLong(4, sessionId);
                } else {
                    ps.setNull(4, Types.BIGINT);
                }
                ps.executeUpdate();
            }

            List<Map<String, Object>> items = fetchCartItems(conn, userId);
            return cartResponse(items);
        } catch (Exception ex) {
            return errorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to add item to cart.");
        }
    }

    /**
     * DELETE /api/cart/{listingId}
     * Removes a single listing from the authenticated user's cart.
     */
    @DeleteMapping("/{listingId}")
    public ResponseEntity<Map<String, Object>> removeFromCart(
            @PathVariable("listingId") long listingId,
            HttpServletRequest request
    ) {
        AuthenticatedUser actor = jwtService.extractAuthenticatedUser(request);
        if (actor == null) {
            return errorResponse(HttpStatus.UNAUTHORIZED, "Authentication required.");
        }

        try (Connection conn = DatabasePool.getInstance().getConnection()) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "DELETE FROM cart_items WHERE user_id = ? AND listing_id = ?")) {
                ps.setLong(1, actor.getUserId());
                ps.setLong(2, listingId);
                ps.executeUpdate();
            }

            List<Map<String, Object>> items = fetchCartItems(conn, actor.getUserId());
            return cartResponse(items);
        } catch (Exception ex) {
            return errorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to remove item from cart.");
        }
    }

    /**
     * DELETE /api/cart
     * Clears all items from the authenticated user's cart.
     */
    @DeleteMapping
    public ResponseEntity<Map<String, Object>> clearCart(HttpServletRequest request) {
        AuthenticatedUser actor = jwtService.extractAuthenticatedUser(request);
        if (actor == null) {
            return errorResponse(HttpStatus.UNAUTHORIZED, "Authentication required.");
        }

        try (Connection conn = DatabasePool.getInstance().getConnection();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM cart_items WHERE user_id = ?")) {
            ps.setLong(1, actor.getUserId());
            ps.executeUpdate();
            return cartResponse(List.of());
        } catch (Exception ex) {
            return errorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to clear cart.");
        }
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, Object>> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return errorResponse(HttpStatus.BAD_REQUEST, "Invalid listing identifier.");
    }

    private List<Map<String, Object>> fetchCartItems(Connection conn, long userId) throws SQLException {
        List<Map<String, Object>> items = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(CART_ITEMS_SQL)) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Object sessObj = rs.getObject("session_id");
                    Long sessionId = sessObj instanceof Number num ? num.longValue() : null;
                    Double dbAgreedPrice = getNullableDouble(rs, "agreed_price");

                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("cart_item_id", rs.getLong("cart_item_id"));
                    item.put("user_id", rs.getLong("user_id"));
                    item.put("listing_id", rs.getLong("listing_id"));
                    item.put("session_id", sessionId);
                    // Only expose agreed_price as negotiated offer when linked to a negotiation session
                    item.put("agreed_price", sessionId != null ? dbAgreedPrice : null);
                    item.put("title", rs.getString("title"));
                    item.put("category", rs.getString("category"));
                    item.put("original_price", getNullableDouble(rs, "original_price"));
                    item.put("current_asking_price", getNullableDouble(rs, "current_asking_price"));
                    item.put("item_condition", rs.getString("item_condition"));
                    item.put("pickup_location", rs.getString("pickup_location"));
                    item.put("listing_status", rs.getString("listing_status"));
                    item.put("seller_id", rs.getLong("seller_id"));
                    item.put("seller_name", rs.getString("seller_name"));
                    item.put("image_url", rs.getString("image_url"));
                    Timestamp addedAt = rs.getTimestamp("added_at");
                    item.put("added_at", addedAt != null ? addedAt.toInstant().toString() : null);
                    items.add(item);
                }
            }
        }
        return items;
    }

    private ResponseEntity<Map<String, Object>> cartResponse(List<Map<String, Object>> items) {
        CartBundleComposite cartTree = CartHierarchyAssembler.fromCartItems(items);
        Map<String, Object> summary = cartTree.toSummaryMap();

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("success", true);
        resp.put("count", cartTree.getItemCount());
        resp.put("items", items);
        resp.put("cartItems", items);
        resp.put("totalAmount", cartTree.getEffectivePrice());
        resp.put("total_amount", cartTree.getEffectivePrice());
        resp.put("totalOriginalPrice", cartTree.getOriginalPrice());
        resp.put("total_original_price", cartTree.getOriginalPrice());
        resp.put("totalSavings", cartTree.getTotalSavings());
        resp.put("total_savings", cartTree.getTotalSavings());
        resp.put("sellerGroups", summary.get("children"));
        resp.put("seller_groups", summary.get("children"));
        resp.put("cartSummary", summary);
        resp.put("cart_summary", summary);
        return ResponseEntity.ok(resp);
    }

    private Map<String, Object> readJsonBody(HttpServletRequest request) throws IOException {
        byte[] bytes = request.getInputStream().readAllBytes();
        String raw = new String(bytes, StandardCharsets.UTF_8).trim();
        if (raw.isEmpty()) {
            return null;
        }
        return objectMapper.readValue(raw, new TypeReference<Map<String, Object>>() {});
    }

    private static Object firstValue(Map<String, Object> map, String... keys) {
        for (String key : keys) {
            if (map.containsKey(key) && map.get(key) != null) {
                return map.get(key);
            }
        }
        return null;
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

    private static Double getNullableDouble(ResultSet rs, String column) throws SQLException {
        Object obj = rs.getObject(column);
        if (obj == null) {
            return null;
        }
        if (obj instanceof BigDecimal bd) {
            return bd.doubleValue();
        }
        if (obj instanceof Number num) {
            return num.doubleValue();
        }
        try {
            return Double.parseDouble(obj.toString());
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static ResponseEntity<Map<String, Object>> errorResponse(HttpStatus status, String message) {
        Map<String, Object> err = new LinkedHashMap<>();
        err.put("error", message);
        err.put("message", message);
        return ResponseEntity.status(status).body(err);
    }
}
