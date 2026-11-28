package com.haatbodol.patterns.adapter;

import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * <h2>Pattern 10: Adapter Pattern — {@code CashOnHandoverAdapter}</h2>
 *
 * <p><strong>GoF Participant:</strong> {@code Adapter} — adapts {@link CashHandoverLedger}
 * to the uniform {@link PaymentGateway} target interface for {@code CASH_ON_HANDOVER} meetups.</p>
 */
@Component
public class CashOnHandoverAdapter implements PaymentGateway {

    private final CashHandoverLedger cashLedger;

    public CashOnHandoverAdapter() {
        this(new CashHandoverLedger());
    }

    public CashOnHandoverAdapter(CashHandoverLedger cashLedger) {
        if (cashLedger == null) {
            throw new IllegalArgumentException("cashLedger must not be null.");
        }
        this.cashLedger = cashLedger;
    }

    @Override
    public String getPaymentMethodCode() {
        return "CASH_ON_HANDOVER";
    }

    @Override
    public PaymentReceipt charge(String invoiceNumber, double amountBdt, long buyerId, Map<String, Object> metadata) {
        String handoverRef = cashLedger.recordPendingHandover(invoiceNumber, Math.max(0.0, amountBdt));
        return new PaymentReceipt(getPaymentMethodCode(), "PENDING", handoverRef, "Cash on Handover Adapter");
    }
}
