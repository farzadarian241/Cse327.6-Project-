package com.haatbodol.controller;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.haatbodol.patterns.singleton.DatabasePool;
import com.haatbodol.security.AuthenticatedUser;
import com.haatbodol.security.JwtService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * REST Controller for unlocked Direct Chat &amp; Handover coordination ({@code /api/chat/{sessionId}}).
 */
@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private static final String SESSION_DETAIL_SQL = """
            SELECT
                ns.session_id,
                ns.listing_id,
                ns.buyer_id,
                ns.round_count,
                CAST(ns.current_offer_amount AS DOUBLE) AS current_offer_amount,
                ns.last_offered_by_id,
                ns.session_status,
                ns.created_at,
                ns.updated_at,
                p.seller_id,
                p.title,
                p.category,
                p.item_condition,
                p.pickup_location,
                p.listing_status,
                CAST(p.current_asking_price AS DOUBLE) AS current_asking_price,
                img.image_url,
                b.full_name AS buyer_full_name,
                b.email AS buyer_email,
                b.phone_number AS buyer_phone,
                b.campus_area AS buyer_campus_area,
                b.residential_address AS buyer_address,
                b.is_campus_verified AS buyer_verified,
                CAST(b.average_rating AS DOUBLE) AS buyer_rating,
                b.total_reviews AS buyer_reviews,
                s.full_name AS seller_full_name,
                s.email AS seller_email,
                s.phone_number AS seller_phone,
                s.campus_area AS seller_campus_area,
                s.residential_address AS seller_address,
                s.is_campus_verified AS seller_verified,
                CAST(s.average_rating AS DOUBLE) AS seller_rating,
                s.total_reviews AS seller_reviews
            FROM negotiation_sessions ns
            INNER JOIN product_listings p ON ns.listing_id = p.listing_id
            INNER JOIN users b ON ns.buyer_id = b.user_id
            INNER JOIN users s ON p.seller_id = s.user_id
            LEFT JOIN listing_images img ON p.listing_id = img.listing_id AND img.display_order = 1
            WHERE ns.session_id = ?
            LIMIT 1
            """;

    private static final String MESSAGES_SQL = """
            SELECT
                m.message_id,
                m.session_id,
                m.sender_id,
                u.full_name AS sender_name,
                m.message_text,
                m.is_contact_revealed,
                m.sent_at
            FROM direct_chat_messages m
            INNER JOIN users u ON m.sender_id = u.user_id
            WHERE m.session_id = ?
            ORDER BY m.sent_at ASC, m.message_id ASC
            """;

    private static final String ORDER_SQL = """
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
                ur.review_id AS my_review_id
            FROM transaction_orders o
            LEFT JOIN user_reviews ur ON ur.order_id = o.order_id AND ur.reviewer_id = ?
            WHERE o.session_id = ? OR (o.listing_id = ? AND o.buyer_id = ?)
            ORDER BY o.order_id DESC
            LIMIT 1
            """;

    private final JwtService jwtService;
    private final ObjectMapper objectMapper;

    public ChatController(JwtService jwtService, ObjectMapper objectMapper) {
        this.jwtService = jwtService;
        this.objectMapper = objectMapper;
    }

    /**
     * GET /api/chat/{sessionId}
     * Verifies matched participant or active ADMIN and ACCEPTED session status,
     * returning unmasked peer contact info, messages, listing summary, and order status.
     */
    @GetMapping("/{sessionId}")
    public ResponseEntity<Map<String, Object>> getChat(
            @PathVariable("sessionId") long sessionId,
            HttpServletRequest request
    ) {
        AuthenticatedUser actor = jwtService.extractAuthenticatedUser(request);
        if (actor == null) {
            return errorResponse(HttpStatus.UNAUTHORIZED, "Authentication required to access Direct Chat.");
        }

        try (Connection conn = DatabasePool.getInstance().getConnection()) {
            Map<String, Object> session = new LinkedHashMap<>();
            Map<String, Object> listing = new LinkedHashMap<>();
            Map<String, Object> peerContact = new LinkedHashMap<>();

            long listingId;
            long buyerId;
            long sellerId;
            String sessionStatus;
            String listingStatus;

            try (PreparedStatement ps = conn.prepareStatement(SESSION_DETAIL_SQL)) {
                ps.setLong(1, sessionId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return errorResponse(HttpStatus.NOT_FOUND, "Direct Chat session not found.");
                    }

                    listingId = rs.getLong("listing_id");
                    buyerId = rs.getLong("buyer_id");
                    sellerId = rs.getLong("seller_id");
                    sessionStatus = rs.getString("session_status");
                    listingStatus = rs.getString("listing_status");

                    boolean isBuyer = actor.getUserId() == buyerId;
                    boolean isSeller = actor.getUserId() == sellerId;
                    boolean isAdmin = isVerifiedAdmin(conn, actor);

                    if (!isBuyer && !isSeller && !isAdmin) {
                        return errorResponse(
                                HttpStatus.FORBIDDEN,
                                "Access Denied. Only the matched buyer and seller for this deal may view this Direct Chat."
                        );
                    }
                    if (!"ACCEPTED".equalsIgnoreCase(sessionStatus)
                            || (!"RESERVED".equalsIgnoreCase(listingStatus) && !"SOLD".equalsIgnoreCase(listingStatus))) {
                        return errorResponse(
                                HttpStatus.FORBIDDEN,
                                "Direct Chat is only unlocked once an offer is accepted and the deal is locked."
                        );
                    }

                    session.put("session_id", rs.getLong("session_id"));
                    session.put("listing_id", listingId);
                    session.put("buyer_id", buyerId);
                    session.put("seller_id", sellerId);
                    session.put("round_count", rs.getInt("round_count"));
                    session.put("current_offer_amount", getNullableDouble(rs, "current_offer_amount"));
                    session.put("last_offered_by_id", rs.getLong("last_offered_by_id"));
                    session.put("session_status", sessionStatus);
                    Timestamp createdAt = rs.getTimestamp("created_at");
                    session.put("created_at", createdAt != null ? createdAt.toInstant().toString() : null);
                    Timestamp updatedAt = rs.getTimestamp("updated_at");
                    session.put("updated_at", updatedAt != null ? updatedAt.toInstant().toString() : null);

                    listing.put("listing_id", listingId);
                    listing.put("seller_id", sellerId);
                    listing.put("title", rs.getString("title"));
                    listing.put("category", rs.getString("category"));
                    listing.put("item_condition", rs.getString("item_condition"));
                    listing.put("pickup_location", rs.getString("pickup_location"));
                    listing.put("listing_status", listingStatus);
                    listing.put("current_asking_price", getNullableDouble(rs, "current_asking_price"));
                    String imgUrl = rs.getString("image_url");
                    listing.put("image_url", imgUrl);
                    listing.put("images", imgUrl != null && !imgUrl.isBlank() ? List.of(imgUrl) : List.of());

                    if (isSeller) {
                        peerContact.put("user_id", buyerId);
                        peerContact.put("role", "BUYER");
                        peerContact.put("full_name", rs.getString("buyer_full_name"));
                        peerContact.put("email", rs.getString("buyer_email"));
                        peerContact.put("phone_number", rs.getString("buyer_phone"));
                        peerContact.put("campus_area", rs.getString("buyer_campus_area"));
                        peerContact.put("residential_address", rs.getString("buyer_address"));
                        peerContact.put("is_campus_verified", rs.getInt("buyer_verified") == 1);
                        peerContact.put("average_rating", getNullableDouble(rs, "buyer_rating"));
                        peerContact.put("total_reviews", rs.getInt("buyer_reviews"));
                    } else {
                        peerContact.put("user_id", sellerId);
                        peerContact.put("role", "SELLER");
                        peerContact.put("full_name", rs.getString("seller_full_name"));
                        peerContact.put("email", rs.getString("seller_email"));
                        peerContact.put("phone_number", rs.getString("seller_phone"));
                        peerContact.put("campus_area", rs.getString("seller_campus_area"));
                        peerContact.put("residential_address", rs.getString("seller_address"));
                        peerContact.put("is_campus_verified", rs.getInt("seller_verified") == 1);
                        peerContact.put("average_rating", getNullableDouble(rs, "seller_rating"));
                        peerContact.put("total_reviews", rs.getInt("seller_reviews"));
                    }
                }
            }

            List<Map<String, Object>> messages = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(MESSAGES_SQL)) {
                ps.setLong(1, sessionId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Map<String, Object> msg = new LinkedHashMap<>();
                        msg.put("message_id", rs.getLong("message_id"));
                        msg.put("session_id", rs.getLong("session_id"));
                        msg.put("sender_id", rs.getLong("sender_id"));
                        msg.put("sender_name", rs.getString("sender_name"));
                        msg.put("message_text", rs.getString("message_text"));
                        msg.put("is_contact_revealed", rs.getInt("is_contact_revealed") == 1);
                        Timestamp sentAt = rs.getTimestamp("sent_at");
                        msg.put("sent_at", sentAt != null ? sentAt.toInstant().toString() : null);
                        messages.add(msg);
                    }
                }
            }

            Map<String, Object> order = null;
            try (PreparedStatement ps = conn.prepareStatement(ORDER_SQL)) {
                ps.setLong(1, actor.getUserId());
                ps.setLong(2, sessionId);
                ps.setLong(3, listingId);
                ps.setLong(4, buyerId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        order = new LinkedHashMap<>();
                        order.put("order_id", rs.getLong("order_id"));
                        order.put("invoice_number", rs.getString("invoice_number"));
                        order.put("listing_id", rs.getLong("listing_id"));
                        order.put("buyer_id", rs.getLong("buyer_id"));
                        order.put("seller_id", rs.getLong("seller_id"));
                        Object sessObj = rs.getObject("session_id");
                        order.put("session_id", sessObj instanceof Number num ? num.longValue() : null);
                        order.put("final_agreed_price", getNullableDouble(rs, "final_agreed_price"));
                        order.put("payment_method", rs.getString("payment_method"));
                        order.put("payment_status", rs.getString("payment_status"));
                        order.put("delivery_method", rs.getString("delivery_method"));
                        order.put("delivery_status", rs.getString("delivery_status"));
                        order.put("shipping_address", rs.getString("shipping_address"));
                        Timestamp completedAt = rs.getTimestamp("completed_at");
                        order.put("completed_at", completedAt != null ? completedAt.toInstant().toString() : null);
                        boolean hasReviewed = rs.getObject("my_review_id") != null;
                        order.put("has_reviewed", hasReviewed);
                        order.put("hasReviewed", hasReviewed);
                    }
                }
            }

            Map<String, Object> resp = new LinkedHashMap<>();
            resp.put("success", true);
            resp.put("session", session);
            resp.put("listing", listing);
            resp.put("peerContact", peerContact);
            resp.put("messages", messages);
            resp.put("order", order);
            return ResponseEntity.ok(resp);
        } catch (Exception ex) {
            return errorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to load Direct Chat.");
        }
    }

    /**
     * POST /api/chat/{sessionId}
     * Appends a new Direct Chat message for an accepted deal session.
     */
    @PostMapping("/{sessionId}")
    public ResponseEntity<Map<String, Object>> sendMessage(
            @PathVariable("sessionId") long sessionId,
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
            return errorResponse(HttpStatus.BAD_REQUEST, "Message text is required.");
        }

        String messageText = firstNonBlank(body, "messageText", "message_text");
        if (messageText == null) {
            return errorResponse(HttpStatus.BAD_REQUEST, "Message text cannot be empty.");
        }
        if (messageText.length() > 2000) {
            return errorResponse(HttpStatus.BAD_REQUEST, "Message text cannot exceed 2000 characters.");
        }

        try (Connection conn = DatabasePool.getInstance().getConnection()) {
            String authSql = """
                    SELECT
                        ns.buyer_id,
                        ns.session_status,
                        p.seller_id,
                        p.listing_status
                    FROM negotiation_sessions ns
                    INNER JOIN product_listings p ON ns.listing_id = p.listing_id
                    WHERE ns.session_id = ?
                    LIMIT 1
                    """;
            try (PreparedStatement ps = conn.prepareStatement(authSql)) {
                ps.setLong(1, sessionId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return errorResponse(HttpStatus.NOT_FOUND, "Direct Chat session not found.");
                    }
                    long buyerId = rs.getLong("buyer_id");
                    long sellerId = rs.getLong("seller_id");
                    String sessionStatus = rs.getString("session_status");
                    String listingStatus = rs.getString("listing_status");

                    boolean isParticipant = actor.getUserId() == buyerId || actor.getUserId() == sellerId;
                    boolean isAdmin = isVerifiedAdmin(conn, actor);
                    if (!isParticipant && !isAdmin) {
                        return errorResponse(
                                HttpStatus.FORBIDDEN,
                                "Access Denied. Only the matched buyer and seller may send messages here."
                        );
                    }
                    if (!"ACCEPTED".equalsIgnoreCase(sessionStatus)
                            || (!"RESERVED".equalsIgnoreCase(listingStatus) && !"SOLD".equalsIgnoreCase(listingStatus))) {
                        return errorResponse(
                                HttpStatus.FORBIDDEN,
                                "Direct Chat is locked until an offer is accepted."
                        );
                    }
                }
            }

            long messageId;
            String insertSql = """
                    INSERT INTO direct_chat_messages (session_id, sender_id, message_text, is_contact_revealed, sent_at)
                    VALUES (?, ?, ?, 1, NOW())
                    """;
            try (PreparedStatement ps = conn.prepareStatement(insertSql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setLong(1, sessionId);
                ps.setLong(2, actor.getUserId());
                ps.setString(3, messageText);
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (!keys.next()) {
                        throw new SQLException("Failed to retrieve generated message_id.");
                    }
                    messageId = keys.getLong(1);
                }
            }

            Map<String, Object> created = null;
            String fetchSql = """
                    SELECT
                        m.message_id,
                        m.session_id,
                        m.sender_id,
                        u.full_name AS sender_name,
                        m.message_text,
                        m.is_contact_revealed,
                        m.sent_at
                    FROM direct_chat_messages m
                    INNER JOIN users u ON m.sender_id = u.user_id
                    WHERE m.message_id = ?
                    LIMIT 1
                    """;
            try (PreparedStatement ps = conn.prepareStatement(fetchSql)) {
                ps.setLong(1, messageId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        created = new LinkedHashMap<>();
                        created.put("message_id", rs.getLong("message_id"));
                        created.put("session_id", rs.getLong("session_id"));
                        created.put("sender_id", rs.getLong("sender_id"));
                        created.put("sender_name", rs.getString("sender_name"));
                        created.put("message_text", rs.getString("message_text"));
                        created.put("is_contact_revealed", rs.getInt("is_contact_revealed") == 1);
                        Timestamp sentAt = rs.getTimestamp("sent_at");
                        created.put("sent_at", sentAt != null ? sentAt.toInstant().toString() : null);
                    }
                }
            }

            Map<String, Object> resp = new LinkedHashMap<>();
            resp.put("success", true);
            resp.put("message", created);
            return ResponseEntity.status(HttpStatus.CREATED).body(resp);
        } catch (Exception ex) {
            return errorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to send message.");
        }
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, Object>> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return errorResponse(HttpStatus.BAD_REQUEST, "Invalid session identifier.");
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
