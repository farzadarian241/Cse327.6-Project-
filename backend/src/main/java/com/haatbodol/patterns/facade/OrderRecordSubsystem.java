package com.haatbodol.patterns.facade;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

/**
 * Facade subsystem encapsulating {@code transaction_orders} duplicate validation,
 * invoice generation, and order persistence.
 */
@Component
public class OrderRecordSubsystem {

    private static final String ALPHANUM = "0123456789ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final DateTimeFormatter INVOICE_DATE_FMT = DateTimeFormatter.BASIC_ISO_DATE;

    public void assertNoExistingOrder(Connection conn, long listingId, String listingTitle) throws SQLException {
        try (PreparedStatement dupPs = conn.prepareStatement(
                "SELECT order_id FROM transaction_orders WHERE listing_id = ? LIMIT 1 FOR UPDATE")) {
            dupPs.setLong(1, listingId);
            try (ResultSet rs = dupPs.executeQuery()) {
                if (rs.next()) {
                    throw new DealCheckoutFacade.DealCheckoutException(
                            HttpStatus.CONFLICT,
                            "An order has already been placed for \"" + listingTitle + "\"."
                    );
                }
            }
        }
    }

    public String generateUniqueInvoiceNumber(Connection conn) throws SQLException {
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

    public long insertTransactionOrder(
            Connection conn,
            String invoiceNumber,
            long listingId,
            long buyerId,
            long sellerId,
            Long sessionId,
            double finalAgreedPrice,
            String paymentMethod,
            String paymentStatus,
            String deliveryMethod,
            String shippingAddress
    ) throws SQLException {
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
        try (PreparedStatement ps = conn.prepareStatement(insertOrderSql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, invoiceNumber);
            ps.setLong(2, listingId);
            ps.setLong(3, buyerId);
            ps.setLong(4, sellerId);
            if (sessionId != null) {
                ps.setLong(5, sessionId);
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
                return keys.getLong(1);
            }
        }
    }
}
