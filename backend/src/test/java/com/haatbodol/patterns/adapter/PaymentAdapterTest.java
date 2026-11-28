package com.haatbodol.patterns.adapter;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PaymentAdapterTest {

    @Test
    void mobileBankingAdapterTranslatesBkashResponseToPaidReceipt() {
        BkashMerchantApi mockAwareApi = new BkashMerchantApi() {
            @Override
            public Map<String, Object> executeMerchantPayment(
                    String merchantInvoiceNumber,
                    String amountBdtFormatted,
                    String currency
            ) {
                assertEquals("HB-20261128-AB12", merchantInvoiceNumber);
                assertEquals("14500.50", amountBdtFormatted);
                assertEquals("BDT", currency);
                return Map.of(
                        "trxID", "BK9988776655",
                        "transactionStatus", "Completed"
                );
            }
        };

        PaymentGateway gateway = new MobileBankingPaymentAdapter(mockAwareApi);
        assertEquals("MOBILE_BANKING", gateway.getPaymentMethodCode());

        PaymentReceipt receipt = gateway.charge("HB-20261128-AB12", 14500.5, 7L, Map.of());
        assertEquals("MOBILE_BANKING", receipt.paymentMethod());
        assertEquals("PAID", receipt.paymentStatus());
        assertEquals("BK9988776655", receipt.transactionReference());
        assertEquals("bKash Merchant Adapter", receipt.gatewayName());
    }

    @Test
    void cardAdapterConvertsBdtToMinorUnitsAndDelegatesToCardClient() {
        CardProcessorClient customClient = new CardProcessorClient() {
            @Override
            public AuthResult authorizeAndCapture(
                    long customerId,
                    long amountMinorUnits,
                    String isoCurrency,
                    String orderRef
            ) {
                assertEquals(19L, customerId);
                assertEquals(250075L, amountMinorUnits);
                assertEquals("BDT", isoCurrency);
                assertEquals("HB-20261128-CD34", orderRef);
                return new AuthResult(true, "AUTH-XYZ123", "BDT");
            }
        };

        PaymentGateway gateway = new CardPaymentAdapter(customClient);
        assertEquals("CARD", gateway.getPaymentMethodCode());

        PaymentReceipt receipt = gateway.charge("HB-20261128-CD34", 2500.75, 19L, Map.of());
        assertEquals("CARD", receipt.paymentMethod());
        assertEquals("PAID", receipt.paymentStatus());
        assertEquals("AUTH-XYZ123", receipt.transactionReference());
        assertEquals("Card Processor Adapter", receipt.gatewayName());
    }

    @Test
    void cashOnHandoverAdapterRecordsPendingSettlement() {
        PaymentGateway gateway = new CashOnHandoverAdapter();
        assertEquals("CASH_ON_HANDOVER", gateway.getPaymentMethodCode());

        PaymentReceipt receipt = gateway.charge("HB-20261128-EF56", 3200.0, 5L, Map.of());
        assertEquals("CASH_ON_HANDOVER", receipt.paymentMethod());
        assertEquals("PENDING", receipt.paymentStatus());
        assertEquals("COD-HB-20261128-EF56", receipt.transactionReference());
        assertEquals("Cash on Handover Adapter", receipt.gatewayName());
    }

    @Test
    void registryResolvesAllSupportedPaymentMethodsCaseInsensitively() {
        PaymentGatewayRegistry registry = PaymentGatewayRegistry.createDefault();

        assertTrue(registry.isSupported("cash_on_handover"));
        assertTrue(registry.isSupported("MOBILE_BANKING"));
        assertTrue(registry.isSupported("Card"));

        PaymentReceipt bkash = registry.resolve("mobile_banking")
                .charge("HB-20261128-9999", 500.0, 1L, Map.of());
        assertNotNull(bkash.transactionReference());
        assertEquals("PAID", bkash.paymentStatus());

        assertThrows(IllegalArgumentException.class, () -> registry.resolve("CRYPTO"));
    }
}
