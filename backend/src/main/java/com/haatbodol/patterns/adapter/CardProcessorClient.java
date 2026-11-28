package com.haatbodol.patterns.adapter;

import java.util.UUID;

/**
 * <h2>Pattern 10: Adapter Pattern — {@code CardProcessorClient}</h2>
 *
 * <p><strong>GoF Participant:</strong> {@code Adaptee} — simulates a card gateway SDK that
 * expects amounts in integer minor units (paisa/cents) and returns an SDK-specific {@link AuthResult}.</p>
 */
public class CardProcessorClient {

    public AuthResult authorizeAndCapture(
            long customerId,
            long amountMinorUnits,
            String isoCurrency,
            String orderRef
    ) {
        if (customerId <= 0L) {
            throw new IllegalArgumentException("customerId must be positive.");
        }
        if (amountMinorUnits < 0L) {
            throw new IllegalArgumentException("amountMinorUnits must be non-negative.");
        }
        if (orderRef == null || orderRef.isBlank()) {
            throw new IllegalArgumentException("orderRef is required.");
        }

        String authCode = "AUTH-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
        return new AuthResult(true, authCode, isoCurrency);
    }

    public record AuthResult(boolean approved, String authCode, String isoCurrency) {
    }
}
