package com.haatbodol.controller;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.haatbodol.patterns.facade.DealCheckoutFacade;
import com.haatbodol.patterns.facade.DealCheckoutFacade.DealCheckoutException;
import com.haatbodol.patterns.singleton.DatabasePool;
import com.haatbodol.security.AuthenticatedUser;
import com.haatbodol.security.JwtService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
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
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * REST Controller for order checkout, handover completion, and mutual star reviews ({@code /api/orders}).
 */
@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private static final String MY_ORDERS_SQL = """
            SELECT
                o.order_id,
                o.invoice_number,
                o.listing_id,
                o.buyer_id,
                o.seller_id,
                o.session_id,
                CAST(o.final_agreed_price AS DOUBLE) AS final_agreed_price,
                o.payment_method,
                o.payment_status,
                o.delivery_method,
                o.delivery_status,
                o.shipping_address,
                o.completed_at,
                p.title AS listing_title,
                p.category AS listing_category,
                p.item_condition,
                p.pickup_location,
                p.listing_status,
                img.image_url AS listing_image_url,
                b.full_name AS buyer_name,
                s.full_name AS seller_name,
                ur.review_id AS my_review_id,
                ur.star_rating AS my_star_rating,
                ur.feedback_text AS my_feedback_text
            FROM transaction_orders o
            INNER JOIN product_listings p ON o.listing_id = p.listing_id
            INNER JOIN users b ON o.buyer_id = b.user_id
            INNER JOIN users s ON o.seller_id = s.user_id
            LEFT JOIN listing_images img ON p.listing_id = img.listing_id AND img.display_order = 1
            LEFT JOIN user_reviews ur ON ur.order_id = o.order_id AND ur.reviewer_id = ?
            WHERE o.buyer_id = ? OR o.seller_id = ?
            ORDER BY o.completed_at DESC, o.order_id DESC
            """;

    private final JwtService jwtService;
    private final ObjectMapper objectMapper;
    private final DealCheckoutFacade dealCheckoutFacade;

    public OrderController(
            JwtService jwtService,
            ObjectMapper objectMapper,
            DealCheckoutFacade dealCheckoutFacade
    ) {
        this.jwtService = jwtService;
        this.objectMapper = objectMapper;
        this.dealCheckoutFacade = dealCheckoutFacade;
    }

    /**
     * GET /api/orders
     * Returns all buyer and seller transaction orders for the authenticated user with {@code hasReviewed}.
     */
    @GetMapping
    public ResponseEntity<Map<String, Object>> getOrders(HttpServletRequest request) {
        AuthenticatedUser actor = jwtService.extractAuthenticatedUser(request);
        if (actor == null) {
            return errorResponse(HttpStatus.UNAUTHORIZED, "Authentication required.");
        }

        long userId = actor.getUserId();
        try (Connection conn = DatabasePool.getInstance().getConnection();
             PreparedStatement ps = conn.prepareStatement(MY_ORDERS_SQL)) {
            ps.setLong(1, userId);
            ps.setLong(2, userId);
            ps.setLong(3, userId);

            List<Map<String, Object>> orders = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    long buyerId = rs.getLong("buyer_id");
                    long sellerId = rs.getLong("seller_id");
                    Object sessObj = rs.getObject("session_id");
                    Long sessionId = sessObj instanceof Number num ? num.longValue() : null;
                    boolean hasReviewed = rs.getObject("my_review_id") != null;

                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("order_id", rs.getLong("order_id"));
                    row.put("invoice_number", rs.getString("invoice_number"));
                    row.put("listing_id", rs.getLong("listing_id"));
                    row.put("listing_title", rs.getString("listing_title"));
                    row.put("listing_category", rs.getString("listing_category"));
                    row.put("item_condition", rs.getString("item_condition"));
                    row.put("pickup_location", rs.getString("pickup_location"));
                    row.put("listing_status", rs.getString("listing_status"));
                    row.put("listing_image_url", rs.getString("listing_image_url"));
                    row.put("buyer_id", buyerId);
                    row.put("buyer_name", rs.getString("buyer_name"));
                    row.put("seller_id", sellerId);
                    row.put("seller_name", rs.getString("seller_name"));
                    row.put("session_id", sessionId);
                    row.put("role_in_order", buyerId == userId ? "BUYER" : "SELLER");
                    row.put("final_agreed_price", getNullableDouble(rs, "final_agreed_price"));
                    row.put("payment_method", rs.getString("payment_method"));
                    row.put("payment_status", rs.getString("payment_status"));
                    row.put("delivery_method", rs.getString("delivery_method"));
                    row.put("delivery_status", rs.getString("delivery_status"));
                    row.put("shipping_address", rs.getString("shipping_address"));
                    Timestamp completedAt = rs.getTimestamp("completed_at");
                    row.put("completed_at", completedAt != null ? completedAt.toInstant().toString() : null);
                    row.put("has_reviewed", hasReviewed);
                    row.put("hasReviewed", hasReviewed);
                    row.put("userReviewed", hasReviewed);
                    row.put("my_star_rating", rs.getObject("my_star_rating"));
                    row.put("my_feedback_text", rs.getString("my_feedback_text"));
                    orders.add(row);
                }
            }

            Map<String, Object> resp = new LinkedHashMap<>();
            resp.put("success", true);
            resp.put("orders", orders);
            return ResponseEntity.ok(resp);
        } catch (Exception ex) {
            return errorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to retrieve orders.");
        }
    }

    /**
     * POST /api/orders
     * Delegates atomic checkout orchestration to {@link DealCheckoutFacade#completeOrderCheckout}.
     */
    @PostMapping
    public ResponseEntity<Map<String, Object>> createOrder(HttpServletRequest request) {
        AuthenticatedUser actor = jwtService.extractAuthenticatedUser(request);
        if (actor == null) {
            return errorResponse(HttpStatus.UNAUTHORIZED, "Authentication required. Please sign in to checkout.");
        }

        Map<String, Object> body;
        try {
            body = readJsonBody(request);
        } catch (IOException ex) {
            return errorResponse(HttpStatus.BAD_REQUEST, "Invalid JSON request body.");
        }

        Map<String, Object> result = dealCheckoutFacade.completeOrderCheckout(actor, body);
        return ResponseEntity.status(HttpStatus.CREATED).body(result);
    }

    /**
     * PATCH /api/orders/{orderId}/complete
     * Atomically marks delivery_status = 'DELIVERED', payment_status = 'PAID',
     * product_listings.listing_status = 'SOLD', and halts auto_drop_configs.
     */
    @PatchMapping("/{orderId}/complete")
    public ResponseEntity<Map<String, Object>> completeOrder(
            @PathVariable("orderId") long orderId,
            HttpServletRequest request
    ) {
        AuthenticatedUser actor = jwtService.extractAuthenticatedUser(request);
        if (actor == null) {
            return errorResponse(HttpStatus.UNAUTHORIZED, "Authentication required.");
        }

        Connection conn = null;
        try {
            conn = DatabasePool.getInstance().getConnection();
            conn.setAutoCommit(false);

            long listingId;
            long buyerId;
            long sellerId;

            String lockSql = """
                    SELECT order_id, listing_id, buyer_id, seller_id
                    FROM transaction_orders
                    WHERE order_id = ?
                    FOR UPDATE
                    """;
            try (PreparedStatement ps = conn.prepareStatement(lockSql)) {
                ps.setLong(1, orderId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        rollbackQuietly(conn);
                        return errorResponse(HttpStatus.NOT_FOUND, "Order not found.");
                    }
                    listingId = rs.getLong("listing_id");
                    buyerId = rs.getLong("buyer_id");
                    sellerId = rs.getLong("seller_id");
                }
            }

            boolean isParticipant = actor.getUserId() == buyerId || actor.getUserId() == sellerId;
            boolean isAdmin = isVerifiedAdmin(conn, actor);
            if (!isParticipant && !isAdmin) {
                rollbackQuietly(conn);
                return errorResponse(
                        HttpStatus.FORBIDDEN,
                        "Forbidden. Only the buyer, seller, or an administrator can confirm handover."
                );
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE transaction_orders SET delivery_status = 'DELIVERED', payment_status = 'PAID', completed_at = NOW() WHERE order_id = ?")) {
                ps.setLong(1, orderId);
                ps.executeUpdate();
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE product_listings SET listing_status = 'SOLD', updated_at = NOW() WHERE listing_id = ?")) {
                ps.setLong(1, listingId);
                ps.executeUpdate();
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE auto_drop_configs SET is_halted = 1 WHERE listing_id = ?")) {
                ps.setLong(1, listingId);
                ps.executeUpdate();
            }

            conn.commit();

            Map<String, Object> resp = new LinkedHashMap<>();
            resp.put("success", true);
            resp.put("message", "Handover confirmed! Order marked as delivered and listing sold.");
            resp.put("order_id", orderId);
            resp.put("listing_id", listingId);
            resp.put("delivery_status", "DELIVERED");
            resp.put("payment_status", "PAID");
            resp.put("listing_status", "SOLD");
            return ResponseEntity.ok(resp);
        } catch (Exception ex) {
            rollbackQuietly(conn);
            return errorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to complete order handover.");
        } finally {
            closeQuietly(conn);
        }
    }

    /**
     * POST /api/orders/{orderId}/review
     * Inserts a mutual 1-5 star review and atomically recalculates the reviewee's
     * {@code average_rating} and {@code total_reviews} in {@code users}.
     */
    @PostMapping("/{orderId}/review")
    public ResponseEntity<Map<String, Object>> submitReview(
            @PathVariable("orderId") long orderId,
            HttpServletRequest request
    ) {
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
            return errorResponse(HttpStatus.BAD_REQUEST, "starRating is required.");
        }

        Integer starRating = toInteger(firstValue(body, "starRating", "star_rating"));
        if (starRating == null || starRating < 1 || starRating > 5) {
            return errorResponse(HttpStatus.BAD_REQUEST, "starRating must be an integer between 1 and 5.");
        }

        String feedbackText = firstNonBlank(body, "feedbackText", "feedback_text");
        if (feedbackText != null && feedbackText.length() > 500) {
            return errorResponse(HttpStatus.BAD_REQUEST, "Feedback text cannot exceed 500 characters.");
        }

        long reviewerId = actor.getUserId();
        Connection conn = null;

        try {
            conn = DatabasePool.getInstance().getConnection();
            conn.setAutoCommit(false);

            long buyerId;
            long sellerId;
            String deliveryStatus;
            String listingStatus;

            String lockOrderSql = """
                    SELECT
                        o.order_id,
                        o.buyer_id,
                        o.seller_id,
                        o.delivery_status,
                        p.listing_status
                    FROM transaction_orders o
                    INNER JOIN product_listings p ON o.listing_id = p.listing_id
                    WHERE o.order_id = ?
                    FOR UPDATE
                    """;
            try (PreparedStatement ps = conn.prepareStatement(lockOrderSql)) {
                ps.setLong(1, orderId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        rollbackQuietly(conn);
                        return errorResponse(HttpStatus.NOT_FOUND, "Order not found.");
                    }
                    buyerId = rs.getLong("buyer_id");
                    sellerId = rs.getLong("seller_id");
                    deliveryStatus = rs.getString("delivery_status");
                    listingStatus = rs.getString("listing_status");
                }
            }

            if (reviewerId != buyerId && reviewerId != sellerId) {
                rollbackQuietly(conn);
                return errorResponse(
                        HttpStatus.FORBIDDEN,
                        "Forbidden. Only the buyer or seller on this order may submit a review."
                );
            }

            if (!"DELIVERED".equalsIgnoreCase(deliveryStatus) && !"SOLD".equalsIgnoreCase(listingStatus)) {
                rollbackQuietly(conn);
                return errorResponse(
                        HttpStatus.BAD_REQUEST,
                        "Reviews can only be submitted after the order handover is completed."
                );
            }

            long revieweeId = (reviewerId == buyerId) ? sellerId : buyerId;

            // Enforce unique (order_id, reviewer_id) before insert
            try (PreparedStatement dupPs = conn.prepareStatement(
                    "SELECT review_id FROM user_reviews WHERE order_id = ? AND reviewer_id = ? LIMIT 1 FOR UPDATE")) {
                dupPs.setLong(1, orderId);
                dupPs.setLong(2, reviewerId);
                try (ResultSet rs = dupPs.executeQuery()) {
                    if (rs.next()) {
                        rollbackQuietly(conn);
                        return errorResponse(
                                HttpStatus.CONFLICT,
                                "You have already submitted a review for this order."
                        );
                    }
                }
            }

            long reviewId;
            String insertReviewSql = """
                    INSERT INTO user_reviews (order_id, reviewer_id, reviewee_id, star_rating, feedback_text, created_at)
                    VALUES (?, ?, ?, ?, ?, NOW())
                    """;
            try (PreparedStatement ps = conn.prepareStatement(insertReviewSql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setLong(1, orderId);
                ps.setLong(2, reviewerId);
                ps.setLong(3, revieweeId);
                ps.setInt(4, starRating);
                if (feedbackText != null) {
                    ps.setString(5, feedbackText);
                } else {
                    ps.setNull(5, Types.VARCHAR);
                }
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (!keys.next()) {
                        throw new SQLException("Failed to retrieve generated review_id.");
                    }
                    reviewId = keys.getLong(1);
                }
            }

            // Recalculate reviewee average_rating & total_reviews atomically
            double newAverageRating = starRating.doubleValue();
            int newTotalReviews = 1;
            String statsSql = """
                    SELECT COUNT(*) AS total_reviews, COALESCE(ROUND(AVG(star_rating), 2), 0.00) AS average_rating
                    FROM user_reviews
                    WHERE reviewee_id = ?
                    """;
            try (PreparedStatement ps = conn.prepareStatement(statsSql)) {
                ps.setLong(1, revieweeId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        newTotalReviews = rs.getInt("total_reviews");
                        newAverageRating = rs.getDouble("average_rating");
                    }
                }
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE users SET average_rating = ?, total_reviews = ? WHERE user_id = ?")) {
                ps.setDouble(1, newAverageRating);
                ps.setInt(2, newTotalReviews);
                ps.setLong(3, revieweeId);
                ps.executeUpdate();
            }

            conn.commit();

            Map<String, Object> resp = new LinkedHashMap<>();
            resp.put("success", true);
            resp.put("message", "Review submitted successfully.");
            resp.put("review_id", reviewId);
            resp.put("order_id", orderId);
            resp.put("reviewer_id", reviewerId);
            resp.put("reviewee_id", revieweeId);
            resp.put("star_rating", starRating);
            resp.put("average_rating", newAverageRating);
            resp.put("total_reviews", newTotalReviews);
            return ResponseEntity.status(HttpStatus.CREATED).body(resp);
        } catch (Exception ex) {
            rollbackQuietly(conn);
            return errorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to submit review.");
        } finally {
            closeQuietly(conn);
        }
    }

    @ExceptionHandler(DealCheckoutException.class)
    public ResponseEntity<Map<String, Object>> handleDealCheckoutException(DealCheckoutException ex) {
        return errorResponse(ex.getStatus(), ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, Object>> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return errorResponse(HttpStatus.BAD_REQUEST, "Invalid order identifier.");
    }

    private boolean isVerifiedAdmin(Connection conn, AuthenticatedUser actor) {
        if (actor == null || !actor.isAdmin()) {
            return false;
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT account_type, account_status FROM users WHERE user_id = ? LIMIT 1")) {
            ps.setLong(1, actor.getUserId());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return "ADMIN".equalsIgnoreCase(rs.getString("account_type"))
                            && "ACTIVE".equalsIgnoreCase(rs.getString("account_status"));
                }
            }
        } catch (SQLException ignored) {
            return false;
        }
        return false;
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

    private static void rollbackQuietly(Connection conn) {
        if (conn != null) {
            try {
                conn.rollback();
            } catch (SQLException ignored) {
                // Best-effort rollback
            }
        }
    }

    private static void closeQuietly(Connection conn) {
        if (conn != null) {
            try {
                conn.setAutoCommit(true);
            } catch (SQLException ignored) {
                // Ignore
            }
            try {
                conn.close();
            } catch (SQLException ignored) {
                // Ignore
            }
        }
    }

    private static ResponseEntity<Map<String, Object>> errorResponse(HttpStatus status, String message) {
        Map<String, Object> err = new LinkedHashMap<>();
        err.put("error", message);
        err.put("message", message);
        return ResponseEntity.status(status).body(err);
    }
}
