package com.haatbodol.controller;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.haatbodol.patterns.facade.DealCheckoutFacade;
import com.haatbodol.patterns.facade.DealCheckoutFacade.DealCheckoutException;
import com.haatbodol.patterns.observer.MarketplaceEventSubject;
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
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * REST Controller for 3-round anti-lowball price negotiation ({@code /api/offers}).
 */
@RestController
@RequestMapping("/api/offers")
public class OfferController {

    private static final String MY_OFFERS_SQL = """
            SELECT
                ns.session_id,
                ns.listing_id,
                ns.buyer_id,
                ns.round_count,
                CAST(ns.min_slider_price AS DOUBLE) AS min_slider_price,
                CAST(ns.max_slider_price AS DOUBLE) AS max_slider_price,
                CAST(ns.current_offer_amount AS DOUBLE) AS current_offer_amount,
                ns.last_offered_by_id,
                ns.session_status,
                ns.created_at,
                ns.updated_at,
                p.title AS listing_title,
                p.listing_status,
                p.seller_id,
                CAST(p.current_asking_price AS DOUBLE) AS asking_price,
                img.image_url AS listing_image_url,
                s.full_name AS seller_name,
                b.full_name AS buyer_name
            FROM negotiation_sessions ns
            INNER JOIN product_listings p ON ns.listing_id = p.listing_id
            INNER JOIN users s ON p.seller_id = s.user_id
            INNER JOIN users b ON ns.buyer_id = b.user_id
            LEFT JOIN listing_images img ON p.listing_id = img.listing_id AND img.display_order = 1
            WHERE ns.buyer_id = ?
            ORDER BY ns.updated_at DESC, ns.session_id DESC
            """;

    private static final String INCOMING_OFFERS_SQL = """
            SELECT
                ns.session_id,
                ns.listing_id,
                ns.buyer_id,
                ns.round_count,
                CAST(ns.min_slider_price AS DOUBLE) AS min_slider_price,
                CAST(ns.max_slider_price AS DOUBLE) AS max_slider_price,
                CAST(ns.current_offer_amount AS DOUBLE) AS current_offer_amount,
                ns.last_offered_by_id,
                ns.session_status,
                ns.created_at,
                ns.updated_at,
                p.title AS listing_title,
                p.listing_status,
                p.seller_id,
                CAST(p.current_asking_price AS DOUBLE) AS asking_price,
                img.image_url AS listing_image_url,
                s.full_name AS seller_name,
                b.full_name AS buyer_name
            FROM negotiation_sessions ns
            INNER JOIN product_listings p ON ns.listing_id = p.listing_id
            INNER JOIN users s ON p.seller_id = s.user_id
            INNER JOIN users b ON ns.buyer_id = b.user_id
            LEFT JOIN listing_images img ON p.listing_id = img.listing_id AND img.display_order = 1
            WHERE p.seller_id = ?
            ORDER BY ns.updated_at DESC, ns.session_id DESC
            """;

    private final JwtService jwtService;
    private final ObjectMapper objectMapper;
    private final DealCheckoutFacade dealCheckoutFacade;
    private final MarketplaceEventSubject marketplaceEventSubject;

    public OfferController(
            JwtService jwtService,
            ObjectMapper objectMapper,
            DealCheckoutFacade dealCheckoutFacade,
            MarketplaceEventSubject marketplaceEventSubject
    ) {
        this.jwtService = jwtService;
        this.objectMapper = objectMapper;
        this.dealCheckoutFacade = dealCheckoutFacade;
        this.marketplaceEventSubject = marketplaceEventSubject;
    }

    /**
     * GET /api/offers
     * Returns the authenticated user's buyer & seller negotiation sessions with round audits.
     */
    @GetMapping
    public ResponseEntity<Map<String, Object>> getOffers(HttpServletRequest request) {
        AuthenticatedUser actor = jwtService.extractAuthenticatedUser(request);
        if (actor == null) {
            return errorResponse(HttpStatus.UNAUTHORIZED, "Authentication required.");
        }

        long userId = actor.getUserId();
        try (Connection conn = DatabasePool.getInstance().getConnection()) {
            List<Map<String, Object>> myOffers = fetchSessions(conn, MY_OFFERS_SQL, userId);
            List<Map<String, Object>> incomingOffers = fetchSessions(conn, INCOMING_OFFERS_SQL, userId);

            attachRounds(conn, myOffers);
            attachRounds(conn, incomingOffers);

            List<Map<String, Object>> allOffers = new ArrayList<>(myOffers.size() + incomingOffers.size());
            allOffers.addAll(incomingOffers);
            allOffers.addAll(myOffers);

            Map<String, Object> resp = new LinkedHashMap<>();
            resp.put("success", true);
            resp.put("myOffers", myOffers);
            resp.put("incomingOffers", incomingOffers);
            resp.put("offers", allOffers);
            return ResponseEntity.ok(resp);
        } catch (Exception ex) {
            return errorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to retrieve offers.");
        }
    }

    /**
     * POST /api/offers
     * Starts a Round 1 negotiation session strictly within [ceil(asking * 0.70), floor(asking * 0.85)].
     */
    @PostMapping
    public ResponseEntity<Map<String, Object>> createOffer(HttpServletRequest request) {
        AuthenticatedUser actor = jwtService.extractAuthenticatedUser(request);
        if (actor == null) {
            return errorResponse(HttpStatus.UNAUTHORIZED, "Authentication required. Please sign in to make an offer.");
        }

        Map<String, Object> body;
        try {
            body = readJsonBody(request);
        } catch (IOException ex) {
            return errorResponse(HttpStatus.BAD_REQUEST, "Invalid JSON request body.");
        }
        if (body == null) {
            return errorResponse(HttpStatus.BAD_REQUEST, "Request body is required.");
        }

        Long listingId = toLong(firstValue(body, "listingId", "listing_id"));
        Double offerAmount = toDouble(firstValue(body, "offerAmount", "offer_amount"));

        if (listingId == null || listingId <= 0L) {
            return errorResponse(HttpStatus.BAD_REQUEST, "A valid listingId is required.");
        }
        if (offerAmount == null || offerAmount <= 0.0 || offerAmount.isNaN() || offerAmount.isInfinite()) {
            return errorResponse(HttpStatus.BAD_REQUEST, "A positive offerAmount is required.");
        }

        long buyerId = actor.getUserId();
        long sellerId;
        String listingTitle;
        double minSliderPrice;
        double maxSliderPrice;
        long sessionId;
        String buyerName;

        Connection conn = null;
        try {
            conn = DatabasePool.getInstance().getConnection();
            conn.setAutoCommit(false);

            String listingSql = """
                    SELECT
                        p.listing_id,
                        p.seller_id,
                        p.title,
                        p.listing_status,
                        p.is_negotiable,
                        CAST(p.current_asking_price AS DOUBLE) AS current_asking_price
                    FROM product_listings p
                    WHERE p.listing_id = ?
                    LIMIT 1
                    FOR UPDATE
                    """;

            String listingStatus;
            boolean isNegotiable;
            double askingPrice;

            try (PreparedStatement ps = conn.prepareStatement(listingSql)) {
                ps.setLong(1, listingId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        rollbackQuietly(conn);
                        return errorResponse(HttpStatus.NOT_FOUND, "Listing not found.");
                    }
                    sellerId = rs.getLong("seller_id");
                    listingTitle = rs.getString("title");
                    listingStatus = rs.getString("listing_status");
                    isNegotiable = rs.getInt("is_negotiable") == 1;
                    askingPrice = rs.getDouble("current_asking_price");
                }
            }

            if (sellerId == buyerId) {
                rollbackQuietly(conn);
                return errorResponse(HttpStatus.BAD_REQUEST, "You cannot make an offer on your own listing.");
            }
            if (!"AVAILABLE".equalsIgnoreCase(listingStatus)) {
                rollbackQuietly(conn);
                return errorResponse(
                        HttpStatus.CONFLICT,
                        "Offers can only be submitted on AVAILABLE listings (current status: " + listingStatus + ")."
                );
            }
            if (!isNegotiable) {
                rollbackQuietly(conn);
                return errorResponse(HttpStatus.BAD_REQUEST, "This listing is fixed-price and not negotiable.");
            }

            // Check for existing active session from the same buyer
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT session_id FROM negotiation_sessions WHERE listing_id = ? AND buyer_id = ? AND session_status IN ('PENDING', 'COUNTERED') LIMIT 1 FOR UPDATE")) {
                ps.setLong(1, listingId);
                ps.setLong(2, buyerId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        rollbackQuietly(conn);
                        return errorResponse(
                                HttpStatus.CONFLICT,
                                "You already have an active negotiation session on this listing."
                        );
                    }
                }
            }

            minSliderPrice = Math.ceil(askingPrice * 0.70);
            maxSliderPrice = Math.max(minSliderPrice, Math.floor(askingPrice * 0.85));

            if (offerAmount < minSliderPrice || offerAmount > maxSliderPrice) {
                rollbackQuietly(conn);
                return errorResponse(
                        HttpStatus.BAD_REQUEST,
                        String.format(
                                "Anti-lowball policy: Round 1 offer must be between %s (70%%) and %s (85%%).",
                                formatTaka(minSliderPrice),
                                formatTaka(maxSliderPrice)
                        )
                );
            }

            buyerName = lookupUserName(conn, buyerId, "A buyer");

            String insertSessionSql = """
                    INSERT INTO negotiation_sessions (
                        listing_id,
                        buyer_id,
                        round_count,
                        min_slider_price,
                        max_slider_price,
                        current_offer_amount,
                        last_offered_by_id,
                        session_status,
                        created_at,
                        updated_at
                    ) VALUES (?, ?, 1, ?, ?, ?, ?, 'PENDING', NOW(), NOW())
                    """;
            try (PreparedStatement ps = conn.prepareStatement(insertSessionSql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setLong(1, listingId);
                ps.setLong(2, buyerId);
                ps.setDouble(3, minSliderPrice);
                ps.setDouble(4, maxSliderPrice);
                ps.setDouble(5, offerAmount);
                ps.setLong(6, buyerId);
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (!keys.next()) {
                        throw new SQLException("Failed to retrieve generated session_id.");
                    }
                    sessionId = keys.getLong(1);
                }
            }

            insertOfferRound(conn, sessionId, buyerId, 1, offerAmount, "INITIAL_OFFER");
            conn.commit();
        } catch (Exception ex) {
            rollbackQuietly(conn);
            return errorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to submit offer.");
        } finally {
            closeQuietly(conn);
        }

        Map<String, Object> eventPayload = new LinkedHashMap<>();
        eventPayload.put("userId", sellerId);
        eventPayload.put("listingId", listingId);
        eventPayload.put("sessionId", sessionId);
        eventPayload.put("listingTitle", listingTitle);
        eventPayload.put("offerAmount", offerAmount);
        eventPayload.put("buyerName", buyerName);
        marketplaceEventSubject.notifyObservers("OFFER_RECEIVED", eventPayload);

        Map<String, Object> sessionObj = new LinkedHashMap<>();
        sessionObj.put("session_id", sessionId);
        sessionObj.put("listing_id", listingId);
        sessionObj.put("buyer_id", buyerId);
        sessionObj.put("seller_id", sellerId);
        sessionObj.put("round_count", 1);
        sessionObj.put("min_slider_price", minSliderPrice);
        sessionObj.put("max_slider_price", maxSliderPrice);
        sessionObj.put("current_offer_amount", offerAmount);
        sessionObj.put("last_offered_by_id", buyerId);
        sessionObj.put("session_status", "PENDING");

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("success", true);
        resp.put("message", "Offer submitted successfully.");
        resp.put("session_id", sessionId);
        resp.put("sessionId", sessionId);
        resp.put("session", sessionObj);
        return ResponseEntity.status(HttpStatus.CREATED).body(resp);
    }

    /**
     * POST /api/offers/{sessionId}/counter
     * Submits a Round 2 or Round 3 counter-offer, blocking any counter when round_count >= 3.
     */
    @PostMapping("/{sessionId}/counter")
    public ResponseEntity<Map<String, Object>> counterOffer(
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
            return errorResponse(HttpStatus.BAD_REQUEST, "Request body is required.");
        }

        Double offerAmount = toDouble(firstValue(body, "offerAmount", "offer_amount"));
        if (offerAmount == null || offerAmount <= 0.0 || offerAmount.isNaN() || offerAmount.isInfinite()) {
            return errorResponse(HttpStatus.BAD_REQUEST, "A positive counter-offer amount is required.");
        }

        long actorId = actor.getUserId();
        long listingId;
        long buyerId;
        long sellerId;
        int nextRound;
        String listingTitle;
        String actorName;

        Connection conn = null;
        try {
            conn = DatabasePool.getInstance().getConnection();
            conn.setAutoCommit(false);

            String lockSql = """
                    SELECT
                        ns.session_id,
                        ns.listing_id,
                        ns.buyer_id,
                        ns.round_count,
                        CAST(ns.min_slider_price AS DOUBLE) AS min_slider_price,
                        CAST(ns.max_slider_price AS DOUBLE) AS max_slider_price,
                        ns.last_offered_by_id,
                        ns.session_status,
                        p.seller_id,
                        p.title AS listing_title,
                        p.listing_status,
                        CAST(p.current_asking_price AS DOUBLE) AS current_asking_price
                    FROM negotiation_sessions ns
                    INNER JOIN product_listings p ON ns.listing_id = p.listing_id
                    WHERE ns.session_id = ?
                    FOR UPDATE
                    """;

            int currentRound;
            double minSliderPrice;
            double askingPrice;
            long lastOfferedById;
            String sessionStatus;
            String listingStatus;

            try (PreparedStatement ps = conn.prepareStatement(lockSql)) {
                ps.setLong(1, sessionId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        rollbackQuietly(conn);
                        return errorResponse(HttpStatus.NOT_FOUND, "Negotiation session not found.");
                    }
                    listingId = rs.getLong("listing_id");
                    buyerId = rs.getLong("buyer_id");
                    sellerId = rs.getLong("seller_id");
                    currentRound = rs.getInt("round_count");
                    minSliderPrice = rs.getDouble("min_slider_price");
                    lastOfferedById = rs.getLong("last_offered_by_id");
                    sessionStatus = rs.getString("session_status");
                    listingTitle = rs.getString("listing_title");
                    listingStatus = rs.getString("listing_status");
                    askingPrice = rs.getDouble("current_asking_price");
                }
            }

            if (actorId != buyerId && actorId != sellerId) {
                rollbackQuietly(conn);
                return errorResponse(HttpStatus.FORBIDDEN, "You are not a participant in this negotiation.");
            }
            if (!"AVAILABLE".equalsIgnoreCase(listingStatus)) {
                rollbackQuietly(conn);
                return errorResponse(
                        HttpStatus.CONFLICT,
                        "This listing is no longer available (" + listingStatus + ")."
                );
            }
            if (!"PENDING".equalsIgnoreCase(sessionStatus) && !"COUNTERED".equalsIgnoreCase(sessionStatus)) {
                rollbackQuietly(conn);
                return errorResponse(
                        HttpStatus.BAD_REQUEST,
                        "This negotiation session is already closed (" + sessionStatus + ")."
                );
            }
            if (lastOfferedById == actorId) {
                rollbackQuietly(conn);
                return errorResponse(
                        HttpStatus.BAD_REQUEST,
                        "It is not your turn. Please wait for the other party to respond."
                );
            }
            if (currentRound >= 3) {
                rollbackQuietly(conn);
                return errorResponse(
                        HttpStatus.BAD_REQUEST,
                        "Maximum 3 negotiation rounds reached. Only Accept or Reject is allowed."
                );
            }

            if (offerAmount < minSliderPrice || offerAmount > askingPrice) {
                rollbackQuietly(conn);
                return errorResponse(
                        HttpStatus.BAD_REQUEST,
                        String.format(
                                "Counter-offer must be between %s and %s.",
                                formatTaka(minSliderPrice),
                                formatTaka(askingPrice)
                        )
                );
            }

            nextRound = currentRound + 1;
            actorName = lookupUserName(conn, actorId, actorId == sellerId ? "The seller" : "The buyer");

            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE negotiation_sessions SET round_count = ?, current_offer_amount = ?, last_offered_by_id = ?, session_status = 'COUNTERED', updated_at = NOW() WHERE session_id = ?")) {
                ps.setInt(1, nextRound);
                ps.setDouble(2, offerAmount);
                ps.setLong(3, actorId);
                ps.setLong(4, sessionId);
                ps.executeUpdate();
            }

            insertOfferRound(conn, sessionId, actorId, nextRound, offerAmount, "COUNTER_OFFER");
            conn.commit();
        } catch (Exception ex) {
            rollbackQuietly(conn);
            return errorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to submit counter-offer.");
        } finally {
            closeQuietly(conn);
        }

        long counterpartyId = (actorId == sellerId) ? buyerId : sellerId;
        Map<String, Object> eventPayload = new LinkedHashMap<>();
        eventPayload.put("userId", counterpartyId);
        eventPayload.put("listingId", listingId);
        eventPayload.put("sessionId", sessionId);
        eventPayload.put("listingTitle", listingTitle);
        eventPayload.put("offerAmount", offerAmount);
        eventPayload.put("roundNumber", nextRound);
        eventPayload.put("actorName", actorName);
        marketplaceEventSubject.notifyObservers("OFFER_COUNTERED", eventPayload);

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("success", true);
        resp.put("message", "Counter-offer submitted.");
        resp.put("session_id", sessionId);
        resp.put("sessionId", sessionId);
        resp.put("round_count", nextRound);
        resp.put("current_offer_amount", offerAmount);
        resp.put("last_offered_by_id", actorId);
        resp.put("session_status", "COUNTERED");
        return ResponseEntity.ok(resp);
    }

    /**
     * POST /api/offers/{sessionId}/accept
     * Delegates to {@link DealCheckoutFacade#acceptOfferAndLockDeal(long, AuthenticatedUser)}.
     */
    @PostMapping("/{sessionId}/accept")
    public ResponseEntity<Map<String, Object>> acceptOffer(
            @PathVariable("sessionId") long sessionId,
            HttpServletRequest request
    ) {
        AuthenticatedUser actor = jwtService.extractAuthenticatedUser(request);
        if (actor == null) {
            return errorResponse(HttpStatus.UNAUTHORIZED, "Authentication required.");
        }
        Map<String, Object> result = dealCheckoutFacade.acceptOfferAndLockDeal(sessionId, actor);
        return ResponseEntity.ok(result);
    }

    /**
     * POST /api/offers/{sessionId}/reject
     * Marks the negotiation session REJECTED, logs an offer round, and notifies the counterparty.
     */
    @PostMapping("/{sessionId}/reject")
    public ResponseEntity<Map<String, Object>> rejectOffer(
            @PathVariable("sessionId") long sessionId,
            HttpServletRequest request
    ) {
        AuthenticatedUser actor = jwtService.extractAuthenticatedUser(request);
        if (actor == null) {
            return errorResponse(HttpStatus.UNAUTHORIZED, "Authentication required.");
        }

        long actorId = actor.getUserId();
        long listingId;
        long buyerId;
        long sellerId;
        int roundCount;
        double offerAmount;
        String listingTitle;

        Connection conn = null;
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
                        ns.session_status,
                        p.seller_id,
                        p.title AS listing_title
                    FROM negotiation_sessions ns
                    INNER JOIN product_listings p ON ns.listing_id = p.listing_id
                    WHERE ns.session_id = ?
                    FOR UPDATE
                    """;
            String sessionStatus;
            try (PreparedStatement ps = conn.prepareStatement(lockSql)) {
                ps.setLong(1, sessionId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        rollbackQuietly(conn);
                        return errorResponse(HttpStatus.NOT_FOUND, "Negotiation session not found.");
                    }
                    listingId = rs.getLong("listing_id");
                    buyerId = rs.getLong("buyer_id");
                    sellerId = rs.getLong("seller_id");
                    roundCount = rs.getInt("round_count");
                    offerAmount = rs.getDouble("current_offer_amount");
                    sessionStatus = rs.getString("session_status");
                    listingTitle = rs.getString("listing_title");
                }
            }

            if (actorId != buyerId && actorId != sellerId) {
                rollbackQuietly(conn);
                return errorResponse(HttpStatus.FORBIDDEN, "You are not a participant in this negotiation.");
            }
            if (!"PENDING".equalsIgnoreCase(sessionStatus) && !"COUNTERED".equalsIgnoreCase(sessionStatus)) {
                rollbackQuietly(conn);
                return errorResponse(
                        HttpStatus.BAD_REQUEST,
                        "Cannot reject a negotiation session with status " + sessionStatus + "."
                );
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE negotiation_sessions SET session_status = 'REJECTED', last_offered_by_id = ?, updated_at = NOW() WHERE session_id = ?")) {
                ps.setLong(1, actorId);
                ps.setLong(2, sessionId);
                ps.executeUpdate();
            }

            insertOfferRound(conn, sessionId, actorId, Math.max(1, roundCount), offerAmount, "REJECTED");
            conn.commit();
        } catch (Exception ex) {
            rollbackQuietly(conn);
            return errorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to reject offer.");
        } finally {
            closeQuietly(conn);
        }

        long counterpartyId = (actorId == sellerId) ? buyerId : sellerId;
        Map<String, Object> eventPayload = new LinkedHashMap<>();
        eventPayload.put("userId", counterpartyId);
        eventPayload.put("listingId", listingId);
        eventPayload.put("sessionId", sessionId);
        eventPayload.put("listingTitle", listingTitle);
        eventPayload.put("offerAmount", offerAmount);
        marketplaceEventSubject.notifyObservers("OFFER_REJECTED", eventPayload);

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("success", true);
        resp.put("message", "Offer rejected.");
        resp.put("session_id", sessionId);
        resp.put("sessionId", sessionId);
        resp.put("session_status", "REJECTED");
        return ResponseEntity.ok(resp);
    }

    @ExceptionHandler(DealCheckoutException.class)
    public ResponseEntity<Map<String, Object>> handleDealCheckoutException(DealCheckoutException ex) {
        return errorResponse(ex.getStatus(), ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, Object>> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return errorResponse(HttpStatus.BAD_REQUEST, "Invalid session identifier.");
    }

    private List<Map<String, Object>> fetchSessions(Connection conn, String sql, long userId) throws SQLException {
        List<Map<String, Object>> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("session_id", rs.getLong("session_id"));
                    row.put("listing_id", rs.getLong("listing_id"));
                    row.put("listing_title", rs.getString("listing_title"));
                    row.put("listing_status", rs.getString("listing_status"));
                    row.put("listing_image_url", rs.getString("listing_image_url"));
                    row.put("asking_price", getNullableDouble(rs, "asking_price"));
                    row.put("seller_id", rs.getLong("seller_id"));
                    row.put("seller_name", rs.getString("seller_name"));
                    row.put("buyer_id", rs.getLong("buyer_id"));
                    row.put("buyer_name", rs.getString("buyer_name"));
                    row.put("round_count", rs.getInt("round_count"));
                    row.put("min_slider_price", getNullableDouble(rs, "min_slider_price"));
                    row.put("max_slider_price", getNullableDouble(rs, "max_slider_price"));
                    row.put("current_offer_amount", getNullableDouble(rs, "current_offer_amount"));
                    row.put("last_offered_by_id", rs.getLong("last_offered_by_id"));
                    row.put("session_status", rs.getString("session_status"));
                    Timestamp createdAt = rs.getTimestamp("created_at");
                    row.put("created_at", createdAt != null ? createdAt.toInstant().toString() : null);
                    Timestamp updatedAt = rs.getTimestamp("updated_at");
                    row.put("updated_at", updatedAt != null ? updatedAt.toInstant().toString() : null);
                    row.put("rounds", new ArrayList<Map<String, Object>>());
                    list.add(row);
                }
            }
        }
        return list;
    }

    private void attachRounds(Connection conn, List<Map<String, Object>> sessions) throws SQLException {
        if (sessions.isEmpty()) {
            return;
        }
        StringBuilder placeholders = new StringBuilder();
        Map<Long, List<Map<String, Object>>> roundsBySession = new LinkedHashMap<>();
        for (int i = 0; i < sessions.size(); i++) {
            long sid = ((Number) sessions.get(i).get("session_id")).longValue();
            roundsBySession.put(sid, new ArrayList<>());
            if (i > 0) {
                placeholders.append(", ");
            }
            placeholders.append("?");
        }

        String sql = """
                SELECT
                    r.round_id,
                    r.session_id,
                    r.offered_by_id,
                    u.full_name AS offered_by_name,
                    r.round_number,
                    CAST(r.offer_amount AS DOUBLE) AS offer_amount,
                    r.action_type,
                    r.created_at
                FROM offer_rounds r
                INNER JOIN users u ON r.offered_by_id = u.user_id
                WHERE r.session_id IN (""" + placeholders + ") ORDER BY r.round_number ASC, r.round_id ASC";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            int idx = 1;
            for (Long sid : roundsBySession.keySet()) {
                ps.setLong(idx++, sid);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    long sid = rs.getLong("session_id");
                    Map<String, Object> round = new LinkedHashMap<>();
                    round.put("round_id", rs.getLong("round_id"));
                    round.put("session_id", sid);
                    round.put("offered_by_id", rs.getLong("offered_by_id"));
                    round.put("offered_by_name", rs.getString("offered_by_name"));
                    round.put("round_number", rs.getInt("round_number"));
                    round.put("offer_amount", getNullableDouble(rs, "offer_amount"));
                    round.put("action_type", rs.getString("action_type"));
                    Timestamp createdAt = rs.getTimestamp("created_at");
                    round.put("created_at", createdAt != null ? createdAt.toInstant().toString() : null);
                    List<Map<String, Object>> bucket = roundsBySession.get(sid);
                    if (bucket != null) {
                        bucket.add(round);
                    }
                }
            }
        }

        for (Map<String, Object> session : sessions) {
            long sid = ((Number) session.get("session_id")).longValue();
            session.put("rounds", roundsBySession.getOrDefault(sid, List.of()));
        }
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

    private static String lookupUserName(Connection conn, long userId, String fallback) {
        try (PreparedStatement ps = conn.prepareStatement("SELECT full_name FROM users WHERE user_id = ? LIMIT 1")) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    String name = rs.getString("full_name");
                    if (name != null && !name.isBlank()) {
                        return name.trim();
                    }
                }
            }
        } catch (SQLException ignored) {
            // Fall back
        }
        return fallback;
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

    private static ResponseEntity<Map<String, Object>> errorResponse(HttpStatus status, String message) {
        Map<String, Object> err = new LinkedHashMap<>();
        err.put("error", message);
        err.put("message", message);
        return ResponseEntity.status(status).body(err);
    }
}
