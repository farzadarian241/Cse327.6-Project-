package com.haatbodol.patterns.facade;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * Facade subsystem encapsulating {@code product_listings} and {@code auto_drop_configs}
 * state locking, reservation, and Auto-Drop halting.
 */
@Component
public class ListingInventorySubsystem {

    public record LockedListing(
            long listingId,
            long sellerId,
            String title,
            String listingStatus,
            double askingPrice
    ) {
    }

    public LockedListing lockListing(Connection conn, long listingId) throws SQLException {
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
        try (PreparedStatement ps = conn.prepareStatement(lockListingSql)) {
            ps.setLong(1, listingId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new DealCheckoutFacade.DealCheckoutException(
                            HttpStatus.NOT_FOUND,
                            "Listing #" + listingId + " was not found."
                    );
                }
                return new LockedListing(
                        rs.getLong("listing_id"),
                        rs.getLong("seller_id"),
                        rs.getString("title"),
                        rs.getString("listing_status"),
                        rs.getDouble("current_asking_price")
                );
            }
        }
    }

    public void reserveListingAndHaltAutoDrop(Connection conn, long listingId) throws SQLException {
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
    }
}
