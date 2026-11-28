package com.haatbodol.patterns.adapter;

import java.util.Map;

/**
 * <h2>Pattern 10: Adapter Pattern — {@code PaymentGateway}</h2>
 *
 * <p><strong>GoF Classification:</strong> Structural Pattern (Object Adapter)</p>
 * <p><strong>GoF Participant:</strong> {@code Target} — defines the uniform payment processing
 * interface expected by {@link com.haatbodol.patterns.facade.DealCheckoutFacade} regardless of
 * the underlying provider's native API.</p>
 */
public interface PaymentGateway {

    /**
     * Returns the canonical {@code transaction_orders.payment_method} code handled by this adapter.
     */
    String getPaymentMethodCode();

    /**
     * Processes or records payment for a checkout order and returns a normalized {@link PaymentReceipt}.
     *
     * @param invoiceNumber unique HaatBodol order invoice number
     * @param amountBdt     agreed payable amount in BDT
     * @param buyerId       authenticated buyer user ID
     * @param metadata      optional checkout request payload
     * @return normalized payment receipt
     */
    PaymentReceipt charge(String invoiceNumber, double amountBdt, long buyerId, Map<String, Object> metadata);
}
