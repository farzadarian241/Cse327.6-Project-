package com.haatbodol.patterns.adapter;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * <h2>Pattern 10: Adapter Pattern — {@code BkashMerchantApi}</h2>
 *
 * <p><strong>GoF Participant:</strong> {@code Adaptee} — simulates a local Bangladeshi mobile
 * banking merchant API whose method signature ({@code String} formatted amount, currency code)
 * and response map keys ({@code trxID}, {@code transactionStatus}) do not match {@link PaymentGateway}.</p>
 */
public class BkashMerchantApi {

    public Map<String, Object> executeMerchantPayment(
            String merchantInvoiceNumber,
            String amountBdtFormatted,
            String currency
    ) {
        if (merchantInvoiceNumber == null || merchantInvoiceNumber.isBlank()) {
            throw new IllegalArgumentException("merchantInvoiceNumber is required.");
        }
        if (amountBdtFormatted == null || Double.parseDouble(amountBdtFormatted) < 0.0) {
            throw new IllegalArgumentException("amountBdtFormatted must be non-negative.");
        }

        String trxId = "BK" + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("trxID", trxId);
        response.put("merchantInvoiceNumber", merchantInvoiceNumber);
        response.put("amount", amountBdtFormatted);
        response.put("currency", currency);
        response.put("transactionStatus", "Completed");
        return response;
    }
}
