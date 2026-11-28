package com.haatbodol.patterns.adapter;

import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * <h2>Pattern 10: Adapter Pattern — {@code CardPaymentAdapter}</h2>
 *
 * <p><strong>GoF Participant:</strong> {@code Adapter} — adapts {@link CardProcessorClient}
 * (which operates on integer minor units and returns {@link CardProcessorClient.AuthResult})
 * to the uniform {@link PaymentGateway} target interface for {@code CARD} checkouts.</p>
 */
@Component
public class CardPaymentAdapter implements PaymentGateway {

    private final CardProcessorClient cardClient;

    public CardPaymentAdapter() {
        this(new CardProcessorClient());
    }

    public CardPaymentAdapter(CardProcessorClient cardClient) {
        if (cardClient == null) {
            throw new IllegalArgumentException("cardClient must not be null.");
        }
        this.cardClient = cardClient;
    }

    @Override
    public String getPaymentMethodCode() {
        return "CARD";
    }

    @Override
    public PaymentReceipt charge(String invoiceNumber, double amountBdt, long buyerId, Map<String, Object> metadata) {
        long minorUnits = Math.round(Math.max(0.0, amountBdt) * 100.0);
        CardProcessorClient.AuthResult result = cardClient.authorizeAndCapture(buyerId, minorUnits, "BDT", invoiceNumber);
        String paymentStatus = result.approved() ? "PAID" : "PENDING";
        return new PaymentReceipt(getPaymentMethodCode(), paymentStatus, result.authCode(), "Card Processor Adapter");
    }
}
