package com.haatbodol.patterns.adapter;

import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Resolves the appropriate {@link PaymentGateway} adapter for a checkout payment method code.
 */
@Component
public class PaymentGatewayRegistry {

    private final Map<String, PaymentGateway> gatewaysByCode = new LinkedHashMap<>();

    public PaymentGatewayRegistry(List<PaymentGateway> gateways) {
        if (gateways != null) {
            for (PaymentGateway gateway : gateways) {
                if (gateway != null && gateway.getPaymentMethodCode() != null) {
                    gatewaysByCode.put(gateway.getPaymentMethodCode().toUpperCase(Locale.ROOT), gateway);
                }
            }
        }
    }

    /**
     * Creates a default registry populated with all built-in HaatBodol payment adapters.
     */
    public static PaymentGatewayRegistry createDefault() {
        return new PaymentGatewayRegistry(List.of(
                new CashOnHandoverAdapter(),
                new MobileBankingPaymentAdapter(),
                new CardPaymentAdapter()
        ));
    }

    public boolean isSupported(String paymentMethod) {
        if (paymentMethod == null || paymentMethod.isBlank()) {
            return false;
        }
        return gatewaysByCode.containsKey(paymentMethod.trim().toUpperCase(Locale.ROOT));
    }

    public PaymentGateway resolve(String paymentMethod) {
        if (paymentMethod == null || paymentMethod.isBlank()) {
            throw new IllegalArgumentException("paymentMethod is required.");
        }
        String normalized = paymentMethod.trim().toUpperCase(Locale.ROOT);
        PaymentGateway gateway = gatewaysByCode.get(normalized);
        if (gateway == null) {
            throw new IllegalArgumentException(
                    "Invalid paymentMethod. Allowed: CASH_ON_HANDOVER, MOBILE_BANKING, CARD."
            );
        }
        return gateway;
    }
}
