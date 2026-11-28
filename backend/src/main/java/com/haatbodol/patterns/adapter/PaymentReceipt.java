package com.haatbodol.patterns.adapter;

/**
 * Normalized payment outcome returned by any {@link PaymentGateway} adapter.
 *
 * @param paymentMethod        canonical HaatBodol payment method ({@code CASH_ON_HANDOVER}, {@code MOBILE_BANKING}, {@code CARD})
 * @param paymentStatus        MySQL-compatible {@code transaction_orders.payment_status} ({@code PENDING} or {@code PAID})
 * @param transactionReference provider reference or authorization code
 * @param gatewayName          human-readable adapter/provider name
 */
public record PaymentReceipt(
        String paymentMethod,
        String paymentStatus,
        String transactionReference,
        String gatewayName
) {
}
