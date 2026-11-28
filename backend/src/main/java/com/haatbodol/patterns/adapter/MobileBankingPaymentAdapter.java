package com.haatbodol.patterns.adapter;

import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Map;

/**
 * <h2>Pattern 10: Adapter Pattern — {@code MobileBankingPaymentAdapter}</h2>
 *
 * <p><strong>GoF Participant:</strong> {@code Adapter} — adapts {@link BkashMerchantApi}
 * to the uniform {@link PaymentGateway} target interface for {@code MOBILE_BANKING} checkouts.</p>
 */
@Component
public class MobileBankingPaymentAdapter implements PaymentGateway {

    private final BkashMerchantApi bkashApi;

    public MobileBankingPaymentAdapter() {
        this(new BkashMerchantApi());
    }

    public MobileBankingPaymentAdapter(BkashMerchantApi bkashApi) {
        if (bkashApi == null) {
            throw new IllegalArgumentException("bkashApi must not be null.");
        }
        this.bkashApi = bkashApi;
    }

    @Override
    public String getPaymentMethodCode() {
        return "MOBILE_BANKING";
    }

    @Override
    public PaymentReceipt charge(String invoiceNumber, double amountBdt, long buyerId, Map<String, Object> metadata) {
        String formattedAmount = String.format(Locale.US, "%.2f", Math.max(0.0, amountBdt));
        Map<String, Object> rawResult = bkashApi.executeMerchantPayment(invoiceNumber, formattedAmount, "BDT");

        Object statusObj = rawResult.get("transactionStatus");
        boolean completed = statusObj != null && "Completed".equalsIgnoreCase(statusObj.toString().trim());
        String paymentStatus = completed ? "PAID" : "PENDING";
        String trxId = rawResult.get("trxID") != null ? rawResult.get("trxID").toString() : invoiceNumber;

        return new PaymentReceipt(getPaymentMethodCode(), paymentStatus, trxId, "bKash Merchant Adapter");
    }
}
