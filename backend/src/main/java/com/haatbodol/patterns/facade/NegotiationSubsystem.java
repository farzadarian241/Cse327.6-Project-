package com.haatbodol.patterns.facade;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * Facade subsystem encapsulating {@code negotiation_sessions} and {@code offer_rounds}
 * locking, acceptance, rival-session rejection, and lookup operations.
 */
@Component
public class NegotiationSubsystem {

    public record LockedSession(
            long listingId,
            long buyerId,
            long sellerId,
            int roundCount,
            double agreedPrice,
            long lastOfferedById,
            String sessionStatus,
            String listingTitle,
            String listingStatus
    ) {
    }

    public record RivalSession(long sessionId, long buyerId, int roundCount, double offerAmount) {
    }

    public record AcceptedSession(long sessionId, double offerAmount) {
    }

    public LockedSession lockSessionForAcceptance(Connection conn, long sessionId) throws SQLException {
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
        try (PreparedStatement ps = conn.prepareStatement(lockSql)) {
            ps.setLong(1, sessionId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new DealCheckoutFacade.DealCheckoutException(
                            HttpStatus.NOT_FOUND,
                            "Negotiation session not found."
                    );
                }
                return new LockedSession(
                        rs.getLong("listing_id"),
                        rs.getLong("buyer_id"),
                        rs.getLong("seller_id"),
                        rs.getInt("round_count"),
                        rs.getDouble("current_offer_amount"),
                        rs.getLong("last_offered_by_id"),
                        rs.getString("session_status"),
                        rs.getString("listing_title"),
                        rs.getString("listing_status")
                );
            }
        }
    }

    public void markSessionAccepted(
            Connection conn,
            long sessionId,
            long actorId,
            int roundCount,
            double agreedPrice
    ) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE negotiation_sessions SET session_status = 'ACCEPTED', last_offered_by_id = ?, updated_at = NOW() WHERE session_id = ?")) {
            ps.setLong(1, actorId);
            ps.setLong(2, sessionId);
            ps.executeUpdate();
        }
        insertOfferRound(conn, sessionId, actorId, Math.max(1, roundCount), agreedPrice, "ACCEPTED");
    }

    public List<RivalSession> rejectRivalSessions(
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

    public AcceptedSession findAcceptedSession(Connection conn, long listingId, long buyerId) throws SQLException {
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
                    return new AcceptedSession(
                            rs.getLong("session_id"),
                            rs.getDouble("current_offer_amount")
                    );
                }
            }
        }
        return null;
    }

    public void insertOfferRound(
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
}
