package com.haatbodol.patterns.facade;

import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Facade subsystem encapsulating {@code cart_items} locking, deal-locked cart upserts,
 * and post-checkout cleanup.
 */
@Component
public class CartSubsystem {

    public record CartRow(long cartItemId, long listingId, double agreedPrice, Long sessionId) {
    }

    public void upsertAcceptedDealCartItem(
            Connection conn,
            long buyerId,
            long listingId,
            double agreedPrice,
            long sessionId
    ) throws SQLException {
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
    }

    public Map<Long, CartRow> loadLockedCartByListingId(Connection conn, long buyerId) throws SQLException {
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
        return cartByListingId;
    }

    public void clearListingFromCarts(Connection conn, long listingId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "DELETE FROM cart_items WHERE listing_id = ?")) {
            ps.setLong(1, listingId);
            ps.executeUpdate();
        }
    }
}
