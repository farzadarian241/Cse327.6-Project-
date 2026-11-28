package com.haatbodol.patterns.facade;

import com.haatbodol.patterns.adapter.PaymentGateway;
import com.haatbodol.patterns.adapter.PaymentGatewayRegistry;
import com.haatbodol.patterns.adapter.PaymentReceipt;
import com.haatbodol.patterns.observer.MarketplaceEventSubject;
import com.haatbodol.patterns.singleton.DatabasePool;
import com.haatbodol.security.AuthenticatedUser;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * <h2>Pattern 5: Facade Pattern — {@code DealCheckoutFacade}</h2>
 *
 * <p><strong>GoF Participant:</strong> {@code Facade} — provides a unified, high-level API
 * that orchestrates multi-table atomic JDBC transactions across {@code negotiation_sessions},
 * {@code offer_rounds}, {@code product_listings}, {@code auto_drop_configs},
 * {@code cart_items}, {@code direct_chat_messages}, {@code transaction_orders}, and
 * {@link MarketplaceEventSubject}.</p>
 */
@Service
public class DealCheckoutFacade {

    private static final String ALPHANUM = "0123456789ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final DateTimeFormatter INVOICE_DATE_FMT = DateTimeFormatter.BASIC_ISO_DATE;

    private static final Set<String> ALLOWED_DELIVERY_METHODS = Set.of(
            "CAMPUS_MEETUP",
            "LOCAL_COURIER"
    );

    private final MarketplaceEventSubject marketplaceEventSubject;
    private final PaymentGatewayRegistry paymentGatewayRegistry;

    public DealCheckoutFacade(MarketplaceEventSubject marketplaceEventSubject) {
        this(marketplaceEventSubject, PaymentGatewayRegistry.createDefault());
    }

    @Autowired
    public DealCheckoutFacade(
            MarketplaceEventSubject marketplaceEventSubject,
            PaymentGatewayRegistry paymentGatewayRegistry
    ) {
        this.marketplaceEventSubject = marketplaceEventSubject;
        this.paymentGatewayRegistry = paymentGatewayRegistry != null
                ? paymentGatewayRegistry
                : PaymentGatewayRegistry.createDefault();
    }

    /**
     * Atomically accepts a negotiation offer, locks the listing as {@code RESERVED},
     * halts Auto-Drop, rejects rival active sessions, upserts the buyer's cart item,
     * unlocks Direct Chat with an initial system message, and notifies all affected users.
     */
    public Map<String, Object> acceptOfferAndLockDeal(long sessionId, AuthenticatedUser actor) {
        if (actor == null) {
            throw new DealCheckoutException(HttpStatus.UNAUTHORIZED, "Authentication required.");
        }

        long actorId = actor.getUserId();
        Connection conn = null;

        long listingId;
        long buyerId;
        long sellerId;
        int roundCount;
        double agreedPrice;
        String listingTitle;
        List<RivalSession> rivalSessions = new ArrayList<>();

        try {
            conn = DatabasePool.getInstance().getConnection();
            conn.setAutoCommit(false);

            String lockSql = """
                    SELECT
                        ns.session_id,
                        ns.listing_id,
                        ns.buyer_id,
                        ns.round_count,
                        CAST(ns.current_offer_amount AS DOUBLE) AS current_offer_amount,
                        ns.last_offered_by_id,
                        ns.session_status,
                        p.seller_id,
                        p.title AS listing_title,
                        p.listing_status
                    FROM negotiation_sessions ns
                    INNER JOIN product_listings p ON ns.listing_id = p.listing_id
                    WHERE ns.session_id = ?
                    FOR UPDATE
                    """;

            long lastOfferedById;
            String sessionStatus;
            String listingStatus;

            try (PreparedStatement ps = conn.prepareStatement(lockSql)) {
                ps.setLong(1, sessionId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        throw new DealCheckoutException(HttpStatus.NOT_FOUND, "Negotiation session not found.");
                    }
                    listingId = rs.getLong("listing_id");
                    buyerId = rs.getLong("buyer_id");
                    sellerId = rs.getLong("seller_id");
                    roundCount = rs.getInt("round_count");
                    agreedPrice = rs.getDouble("current_offer_amount");
                    lastOfferedById = rs.getLong("last_offered_by_id");
                    sessionStatus = rs.getString("session_status");
                    listingTitle = rs.getString("listing_title");
                    listingStatus = rs.getString("listing_status");
                }
            }

            boolean isBuyer = actorId == buyerId;
            boolean isSeller = actorId == sellerId;
            if (!isBuyer && !isSeller) {
                throw new DealCheckoutException(
                        HttpStatus.FORBIDDEN,
                        "You are not authorized to accept this negotiation session."
                );
            }

            if ("ACCEPTED".equalsIgnoreCase(sessionStatus)) {
                throw new DealCheckoutException(HttpStatus.CONFLICT, "This offer has already been accepted.");
            }
            if (!"PENDING".equalsIgnoreCase(sessionStatus) && !"COUNTERED".equalsIgnoreCase(sessionStatus)) {
                throw new DealCheckoutException(
                        HttpStatus.BAD_REQUEST,
                        "Cannot accept a negotiation session with status " + sessionStatus + "."
                );
            }
            if (!"AVAILABLE".equalsIgnoreCase(listingStatus)) {
                throw new DealCheckoutException(
                        HttpStatus.CONFLICT,
                        "This listing is no longer available (" + listingStatus + ")."
                );
            }
            if (lastOfferedById == actorId) {
                throw new DealCheckoutException(
                        HttpStatus.BAD_REQUEST,
                        "You cannot accept your own offer. Wait for the counterparty to respond."
                );
            }

            // 1. Mark session ACCEPTED
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE negotiation_sessions SET session_status = 'ACCEPTED', last_offered_by_id = ?, updated_at = NOW() WHERE session_id = ?")) {
                ps.setLong(1, actorId);
                ps.setLong(2, sessionId);
                ps.executeUpdate();
            }

            insertOfferRound(conn, sessionId, actorId, Math.max(1, roundCount), agreedPrice, "ACCEPTED");

            // 2. Lock listing as RESERVED & halt Auto-Drop
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE product_listings SET listing_status = 'RESERVED', updated_at = NOW() WHERE listing_id = ?")) {
                ps.setLong(1, listingId);
                ps.executeUpdate();
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE auto_drop_configs SET is_halted = 1 WHERE listing_id = ?")) {
                ps.setLong(1, listingId);
                ps.executeUpdate();
            }

            // 3. Reject all rival PENDING / COUNTERED sessions on the same listing
            rivalSessions = rejectRivalSessions(conn, listingId, sessionId, sellerId, "REJECTED");

            // 4. Upsert matched buyer's cart_items & clear stale rival cart entries for this listing
            try (PreparedStatement delPs = conn.prepareStatement(
                    "DELETE FROM cart_items WHERE listing_id = ? AND user_id <> ?")) {
                delPs.setLong(1, listingId);
                delPs.setLong(2, buyerId);
                delPs.executeUpdate();
            }

            String upsertCartSql = """
                    INSERT INTO cart_items (user_id, listing_id, agreed_price, session_id, added_at)
                    VALUES (?, ?, ?, ?, NOW())
                    ON DUPLICATE KEY UPDATE
                        agreed_price = VALUES(agreed_price),
                        session_id = VALUES(session_id)
                    """;
            try (PreparedStatement ps = conn.prepareStatement(upsertCartSql)) {
                ps.setLong(1, buyerId);
                ps.setLong(2, listingId);
                ps.setDouble(3, agreedPrice);
                ps.setLong(4, sessionId);
                ps.executeUpdate();
            }

            // 5. Insert initial unlock message into direct_chat_messages
            String unlockMessage = String.format(
                    "Deal locked at %s for \"%s\"! Direct Chat and verified contact details are now unlocked for safe campus handover.",
                    formatTaka(agreedPrice),
                    listingTitle
            );
            String insertChatSql = """
                    INSERT INTO direct_chat_messages (session_id, sender_id, message_text, is_contact_revealed, sent_at)
                    VALUES (?, ?, ?, 1, NOW())
                    """;
            try (PreparedStatement ps = conn.prepareStatement(insertChatSql)) {
                ps.setLong(1, sessionId);
                ps.setLong(2, actorId);
                ps.setString(3, unlockMessage);
                ps.executeUpdate();
            }

            conn.commit();
        } catch (DealCheckoutException ex) {
            rollbackQuietly(conn);
            throw ex;
        } catch (Exception ex) {
            rollbackQuietly(conn);
            throw new DealCheckoutException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Failed to accept offer and lock deal.",
                    ex
            );
        } finally {
            closeQuietly(conn);
        }

        // 6. Notify buyer, seller, and rival bidders outside the JDBC lock
        Map<String, Object> acceptedPayload = new LinkedHashMap<>();
        acceptedPayload.put("userIds", List.of(buyerId, sellerId));
        acceptedPayload.put("listingId", listingId);
        acceptedPayload.put("sessionId", sessionId);
        acceptedPayload.put("listingTitle", listingTitle);
        acceptedPayload.put("agreedPrice", agreedPrice);
        marketplaceEventSubject.notifyObservers("OFFER_ACCEPTED", acceptedPayload);

        for (RivalSession rival : rivalSessions) {
            Map<String, Object> rivalPayload = new LinkedHashMap<>();
            rivalPayload.put("userId", rival.buyerId());
            rivalPayload.put("listingId", listingId);
            rivalPayload.put("sessionId", rival.sessionId());
            rivalPayload.put("listingTitle", listingTitle);
            rivalPayload.put("offerAmount", rival.offerAmount());
            rivalPayload.put("reason", "Another offer on this listing was accepted.");
            marketplaceEventSubject.notifyObservers("OFFER_REJECTED", rivalPayload);
        }

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("success", true);
        resp.put("message", "Offer accepted! Deal locked, cart updated, and Direct Chat unlocked.");
        resp.put("session_id", sessionId);
        resp.put("sessionId", sessionId);
        resp.put("listing_id", listingId);
        resp.put("listingId", listingId);
        resp.put("listing_status", "RESERVED");
        resp.put("session_status", "ACCEPTED");
        resp.put("agreed_price", agreedPrice);
        resp.put("agreedPrice", agreedPrice);
        resp.put("buyer_id", buyerId);
        resp.put("seller_id", sellerId);
        resp.put("rejectedRivalsCount", rivalSessions.size());
        resp.put("chatUrl", "/dashboard/messages/" + sessionId);
        return resp;
    }

    /**
     * Atomically completes checkout for the buyer's selected cart items (or all cart items),
     * handling both negotiated {@code RESERVED} deals and direct-buy {@code AVAILABLE} listings.
     */
    public Map<String, Object> completeOrderCheckout(
            AuthenticatedUser buyer,
            Map<String, Object> checkoutRequest
    ) {
        if (buyer == null) {
            throw new DealCheckoutException(HttpStatus.UNAUTHORIZED, "Authentication required.");
        }

        Map<String, Object> req = checkoutRequest != null ? checkoutRequest : Map.of();

        String rawPayment = firstNonBlank(req, "paymentMethod", "payment_method");
        String paymentMethod = rawPayment != null ? rawPayment.toUpperCase(Locale.ROOT) : "CASH_ON_HANDOVER";
        final PaymentGateway paymentGateway;
        try {
            paymentGateway = paymentGatewayRegistry.resolve(paymentMethod);
        } catch (IllegalArgumentException ex) {
            throw new DealCheckoutException(HttpStatus.BAD_REQUEST, ex.getMessage());
        }

        String rawDelivery = firstNonBlank(req, "deliveryMethod", "delivery_method");
        String deliveryMethod = rawDelivery != null ? rawDelivery.toUpperCase(Locale.ROOT) : "CAMPUS_MEETUP";
        if (!ALLOWED_DELIVERY_METHODS.contains(deliveryMethod)) {
            throw new DealCheckoutException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid deliveryMethod. Allowed: CAMPUS_MEETUP, LOCAL_COURIER."
            );
        }

        String shippingAddress = firstNonBlank(req, "shippingAddress", "shipping_address");
        if (shippingAddress == null || shippingAddress.length() < 4) {
            throw new DealCheckoutException(
                    HttpStatus.BAD_REQUEST,
                    "Please enter a valid meetup spot or delivery address (at least 4 characters)."
            );
        }
        if (shippingAddress.length() > 255) {
            throw new DealCheckoutException(
                    HttpStatus.BAD_REQUEST,
                    "Shipping address cannot exceed 255 characters."
            );
        }

        List<Long> requestedListingIds = extractListingIds(req);
        List<Map<String, Object>> createdOrders = new ArrayList<>();
        List<RejectedNotificationInfo> rivalNotifications = new ArrayList<>();

        long buyerId = buyer.getUserId();
        Connection conn = null;

        try {
            conn = DatabasePool.getInstance().getConnection();
            conn.setAutoCommit(false);

            // Load buyer's cart items with FOR UPDATE lock
            Map<Long, CartRow> cartByListingId = new LinkedHashMap<>();
            String cartSql = """
                    SELECT
                        cart_item_id,
                        listing_id,
                        CAST(agreed_price AS DOUBLE) AS agreed_price,
                        session_id
                    FROM cart_items
                    WHERE user_id = ?
                    ORDER BY added_at ASC, cart_item_id ASC
                    FOR UPDATE
                    """;
            try (PreparedStatement ps = conn.prepareStatement(cartSql)) {
                ps.setLong(1, buyerId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        long lid = rs.getLong("listing_id");
                        Object sessObj = rs.getObject("session_id");
                        Long sessId = sessObj instanceof Number num ? num.longValue() : null;
                        cartByListingId.put(lid, new CartRow(
                                rs.getLong("cart_item_id"),
                                lid,
                                rs.getDouble("agreed_price"),
                                sessId
                        ));
                    }
                }
            }

            List<Long> targetListingIds = !requestedListingIds.isEmpty()
                    ? requestedListingIds
                    : new ArrayList<>(cartByListingId.keySet());

            if (targetListingIds.isEmpty()) {
                throw new DealCheckoutException(
                        HttpStatus.BAD_REQUEST,
                        "Your cart is empty. Add at least one item before checking out."
                );
            }

            String lockListingSql = """
                    SELECT
                        listing_id,
                        seller_id,
                        title,
                        listing_status,
                        CAST(current_asking_price AS DOUBLE) AS current_asking_price
                    FROM product_listings
                    WHERE listing_id = ?
                    FOR UPDATE
                    """;

            for (long listingId : targetListingIds) {
                long sellerId;
                String listingTitle;
                String listingStatus;
                double askingPrice;

                try (PreparedStatement ps = conn.prepareStatement(lockListingSql)) {
                    ps.setLong(1, listingId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            throw new DealCheckoutException(
                                    HttpStatus.NOT_FOUND,
                                    "Listing #" + listingId + " was not found."
                            );
                        }
                        sellerId = rs.getLong("seller_id");
                        listingTitle = rs.getString("title");
                        listingStatus = rs.getString("listing_status");
                        askingPrice = rs.getDouble("current_asking_price");
                    }
                }

                if (sellerId == buyerId) {
                    throw new DealCheckoutException(
                            HttpStatus.BAD_REQUEST,
                            "You cannot purchase your own listing (\"" + listingTitle + "\")."
                    );
                }

                // Prevent duplicate order for the same listing (uq_order_listing)
                try (PreparedStatement dupPs = conn.prepareStatement(
                        "SELECT order_id FROM transaction_orders WHERE listing_id = ? LIMIT 1 FOR UPDATE")) {
                    dupPs.setLong(1, listingId);
                    try (ResultSet rs = dupPs.executeQuery()) {
                        if (rs.next()) {
                            throw new DealCheckoutException(
                                    HttpStatus.CONFLICT,
                                    "An order has already been placed for \"" + listingTitle + "\"."
                            );
                        }
                    }
                }

                if ("SOLD".equalsIgnoreCase(listingStatus) || "HIDDEN".equalsIgnoreCase(listingStatus)) {
                    throw new DealCheckoutException(
                            HttpStatus.CONFLICT,
                            "\"" + listingTitle + "\" is no longer available (" + listingStatus + ")."
                    );
                }

                // Check whether buyer has an ACCEPTED negotiation session for this listing
                Long acceptedSessionId = null;
                Double acceptedOfferAmount = null;
                String acceptedSql = """
                        SELECT session_id, CAST(current_offer_amount AS DOUBLE) AS current_offer_amount
                        FROM negotiation_sessions
                        WHERE listing_id = ? AND buyer_id = ? AND session_status = 'ACCEPTED'
                        ORDER BY session_id DESC
                        LIMIT 1
                        FOR UPDATE
                        """;
                try (PreparedStatement ps = conn.prepareStatement(acceptedSql)) {
                    ps.setLong(1, listingId);
                    ps.setLong(2, buyerId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            acceptedSessionId = rs.getLong("session_id");
                            acceptedOfferAmount = rs.getDouble("current_offer_amount");
                        }
                    }
                }

                if ("RESERVED".equalsIgnoreCase(listingStatus) && acceptedSessionId == null) {
                    throw new DealCheckoutException(
                            HttpStatus.CONFLICT,
                            "\"" + listingTitle + "\" is currently reserved for another buyer."
                    );
                }

                CartRow cartRow = cartByListingId.get(listingId);
                Long finalSessionId = acceptedSessionId != null
                        ? acceptedSessionId
                        : (cartRow != null ? cartRow.sessionId() : null);

                double finalAgreedPrice;
                if (acceptedOfferAmount != null) {
                    finalAgreedPrice = acceptedOfferAmount;
                } else if (cartRow != null && cartRow.sessionId() != null) {
                    finalAgreedPrice = cartRow.agreedPrice();
                } else {
                    finalAgreedPrice = askingPrice;
                }

                String invoiceNumber = generateUniqueInvoiceNumber(conn);
                PaymentReceipt paymentReceipt = paymentGateway.charge(invoiceNumber, finalAgreedPrice, buyerId, req);
                String paymentStatus = paymentReceipt.paymentStatus();

                String insertOrderSql = """
                        INSERT INTO transaction_orders (
                            invoice_number,
                            listing_id,
                            buyer_id,
                            seller_id,
                            session_id,
                            final_agreed_price,
                            payment_method,
                            payment_status,
                            delivery_method,
                            delivery_status,
                            shipping_address,
                            completed_at
                        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'PROCESSING', ?, NOW())
                        """;
                long orderId;
                try (PreparedStatement ps = conn.prepareStatement(insertOrderSql, Statement.RETURN_GENERATED_KEYS)) {
                    ps.setString(1, invoiceNumber);
                    ps.setLong(2, listingId);
                    ps.setLong(3, buyerId);
                    ps.setLong(4, sellerId);
                    if (finalSessionId != null) {
                        ps.setLong(5, finalSessionId);
                    } else {
                        ps.setNull(5, Types.BIGINT);
                    }
                    ps.setDouble(6, finalAgreedPrice);
                    ps.setString(7, paymentMethod);
                    ps.setString(8, paymentStatus);
                    ps.setString(9, deliveryMethod);
                    ps.setString(10, shippingAddress);
                    ps.executeUpdate();

                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        if (!keys.next()) {
                            throw new SQLException("Failed to retrieve generated order_id.");
                        }
                        orderId = keys.getLong(1);
                    }
                }

                // Lock listing as RESERVED awaiting handover completion, halt Auto-Drop
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE product_listings SET listing_status = 'RESERVED', updated_at = NOW() WHERE listing_id = ?")) {
                    ps.setLong(1, listingId);
                    ps.executeUpdate();
                }

                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE auto_drop_configs SET is_halted = 1 WHERE listing_id = ?")) {
                    ps.setLong(1, listingId);
                    ps.executeUpdate();
                }

                // If direct buy closed open offers, reject them cleanly
                long excludeSession = finalSessionId != null ? finalSessionId : -1L;
                List<RivalSession> rejected = rejectRivalSessions(conn, listingId, excludeSession, sellerId, "REJECTED");
                for (RivalSession r : rejected) {
                    rivalNotifications.add(new RejectedNotificationInfo(r.buyerId(), listingId, r.sessionId(), listingTitle, r.offerAmount()));
                }

                // Remove checked-out listing from buyer's (and any stale) cart_items
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM cart_items WHERE listing_id = ?")) {
                    ps.setLong(1, listingId);
                    ps.executeUpdate();
                }

                Map<String, Object> orderMap = new LinkedHashMap<>();
                orderMap.put("order_id", orderId);
                orderMap.put("orderId", orderId);
                orderMap.put("invoice_number", invoiceNumber);
                orderMap.put("invoiceNumber", invoiceNumber);
                orderMap.put("listing_id", listingId);
                orderMap.put("listingId", listingId);
                orderMap.put("listing_title", listingTitle);
                orderMap.put("listingTitle", listingTitle);
                orderMap.put("buyer_id", buyerId);
                orderMap.put("seller_id", sellerId);
                orderMap.put("session_id", finalSessionId);
                orderMap.put("sessionId", finalSessionId);
                orderMap.put("final_agreed_price", finalAgreedPrice);
                orderMap.put("finalAgreedPrice", finalAgreedPrice);
                orderMap.put("payment_method", paymentMethod);
                orderMap.put("paymentMethod", paymentMethod);
                orderMap.put("payment_status", paymentStatus);
                orderMap.put("paymentStatus", paymentStatus);
                orderMap.put("payment_reference", paymentReceipt.transactionReference());
                orderMap.put("paymentReference", paymentReceipt.transactionReference());
                orderMap.put("payment_gateway", paymentReceipt.gatewayName());
                orderMap.put("paymentGateway", paymentReceipt.gatewayName());
                orderMap.put("delivery_method", deliveryMethod);
                orderMap.put("deliveryMethod", deliveryMethod);
                orderMap.put("delivery_status", "PROCESSING");
                orderMap.put("deliveryStatus", "PROCESSING");
                orderMap.put("shipping_address", shippingAddress);
                orderMap.put("shippingAddress", shippingAddress);
                createdOrders.add(orderMap);
            }

            conn.commit();
        } catch (DealCheckoutException ex) {
            rollbackQuietly(conn);
            throw ex;
        } catch (Exception ex) {
            rollbackQuietly(conn);
            throw new DealCheckoutException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Failed to complete checkout.",
                    ex
            );
        } finally {
            closeQuietly(conn);
        }

        // Notify any bidders whose pending negotiations were closed by a direct buy
        for (RejectedNotificationInfo info : rivalNotifications) {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("userId", info.buyerId());
            payload.put("listingId", info.listingId());
            payload.put("sessionId", info.sessionId());
            payload.put("listingTitle", info.listingTitle());
            payload.put("offerAmount", info.offerAmount());
            payload.put("reason", "This listing was purchased at full asking price.");
            marketplaceEventSubject.notifyObservers("OFFER_REJECTED", payload);
        }

        Map<String, Object> primaryOrder = createdOrders.get(0);
        String primaryInvoice = String.valueOf(primaryOrder.get("invoice_number"));

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("success", true);
        resp.put("message", "Order placed successfully.");
        resp.put("invoice_number", primaryInvoice);
        resp.put("invoiceNumber", primaryInvoice);
        resp.put("order", primaryOrder);
        resp.put("orders", createdOrders);
        return resp;
    }

    private static List<RivalSession> rejectRivalSessions(
            Connection conn,
            long listingId,
            long acceptedSessionId,
            long sellerId,
            String actionType
    ) throws SQLException {
        List<RivalSession> rivals = new ArrayList<>();
        String findRivalsSql = """
                SELECT
                    session_id,
                    buyer_id,
                    round_count,
                    CAST(current_offer_amount AS DOUBLE) AS current_offer_amount
                FROM negotiation_sessions
                WHERE listing_id = ?
                  AND session_id <> ?
                  AND session_status IN ('PENDING', 'COUNTERED')
                FOR UPDATE
                """;
        try (PreparedStatement ps = conn.prepareStatement(findRivalsSql)) {
            ps.setLong(1, listingId);
            ps.setLong(2, acceptedSessionId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    rivals.add(new RivalSession(
                            rs.getLong("session_id"),
                            rs.getLong("buyer_id"),
                            rs.getInt("round_count"),
                            rs.getDouble("current_offer_amount")
                    ));
                }
            }
        }

        if (rivals.isEmpty()) {
            return rivals;
        }

        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE negotiation_sessions SET session_status = 'REJECTED', updated_at = NOW() WHERE listing_id = ? AND session_id <> ? AND session_status IN ('PENDING', 'COUNTERED')")) {
            ps.setLong(1, listingId);
            ps.setLong(2, acceptedSessionId);
            ps.executeUpdate();
        }

        for (RivalSession rival : rivals) {
            insertOfferRound(conn, rival.sessionId(), sellerId, Math.max(1, rival.roundCount()), rival.offerAmount(), actionType);
        }

        return rivals;
    }

    private static void insertOfferRound(
            Connection conn,
            long sessionId,
            long offeredById,
            int roundNumber,
            double offerAmount,
            String actionType
    ) throws SQLException {
        String sql = """
                INSERT INTO offer_rounds (session_id, offered_by_id, round_number, offer_amount, action_type, created_at)
                VALUES (?, ?, ?, ?, ?, NOW())
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, sessionId);
            ps.setLong(2, offeredById);
            ps.setInt(3, roundNumber);
            ps.setDouble(4, offerAmount);
            ps.setString(5, actionType);
            ps.executeUpdate();
        }
    }

    private static String generateUniqueInvoiceNumber(Connection conn) throws SQLException {
        String datePart = LocalDate.now().format(INVOICE_DATE_FMT);
        for (int attempt = 0; attempt < 10; attempt++) {
            StringBuilder suffix = new StringBuilder(4);
            for (int i = 0; i < 4; i++) {
                suffix.append(ALPHANUM.charAt(RANDOM.nextInt(ALPHANUM.length())));
            }
            String candidate = "HB-" + datePart + "-" + suffix;
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT 1 FROM transaction_orders WHERE invoice_number = ? LIMIT 1")) {
                ps.setString(1, candidate);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        return candidate;
                    }
                }
            }
        }
        return "HB-" + datePart + "-" + (System.currentTimeMillis() % 100000);
    }

    private static List<Long> extractListingIds(Map<String, Object> req) {
        Set<Long> ids = new LinkedHashSet<>();
        Object rawList = firstValue(req, "listingIds", "listing_ids");
        if (rawList instanceof Collection<?> coll) {
            for (Object item : coll) {
                Long id = toLong(item);
                if (id != null && id > 0L) {
                    ids.add(id);
                }
            }
        }
        if (ids.isEmpty()) {
            Long singleId = toLong(firstValue(req, "listingId", "listing_id"));
            if (singleId != null && singleId > 0L) {
                ids.add(singleId);
            }
        }
        return new ArrayList<>(ids);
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

    private static String formatTaka(double amount) {
        NumberFormat nf = NumberFormat.getNumberInstance(Locale.US);
        nf.setMaximumFractionDigits(2);
        return "\u09F3" + nf.format(amount);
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

    private record CartRow(long cartItemId, long listingId, double agreedPrice, Long sessionId) {
    }

    private record RivalSession(long sessionId, long buyerId, int roundCount, double offerAmount) {
    }

    private record RejectedNotificationInfo(long buyerId, long listingId, long sessionId, String listingTitle, double offerAmount) {
    }

    /**
     * Domain exception carrying an HTTP status code for deal-lock and checkout errors.
     */
    public static class DealCheckoutException extends RuntimeException {
        private final HttpStatus status;

        public DealCheckoutException(HttpStatus status, String message) {
            super(message);
            this.status = status != null ? status : HttpStatus.BAD_REQUEST;
        }

        public DealCheckoutException(HttpStatus status, String message, Throwable cause) {
            super(message, cause);
            this.status = status != null ? status : HttpStatus.INTERNAL_SERVER_ERROR;
        }

        public HttpStatus getStatus() {
            return status;
        }
    }
}
