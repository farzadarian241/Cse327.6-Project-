package com.haatbodol.patterns.adapter;

/**
 * <h2>Pattern 10: Adapter Pattern — {@code CashHandoverLedger}</h2>
 *
 * <p><strong>GoF Participant:</strong> {@code Adaptee} — records an expected cash-on-handover
 * settlement reference for in-person campus meetups.</p>
 */
public class CashHandoverLedger {

    public String recordPendingHandover(String invoiceRef, double expectedCashBdt) {
        if (invoiceRef == null || invoiceRef.isBlank()) {
            throw new IllegalArgumentException("invoiceRef is required.");
        }
        if (expectedCashBdt < 0.0) {
            throw new IllegalArgumentException("expectedCashBdt must be non-negative.");
        }
        return "COD-" + invoiceRef.trim();
    }
}
