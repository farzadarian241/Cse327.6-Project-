package com.haatbodol.patterns.facade;

import com.haatbodol.patterns.adapter.PaymentGateway;
import com.haatbodol.patterns.adapter.PaymentGatewayRegistry;
import com.haatbodol.patterns.adapter.PaymentReceipt;
import com.haatbodol.patterns.observer.MarketplaceEventSubject;
import com.haatbodol.patterns.singleton.DatabasePool;
import com.haatbodol.security.AuthenticatedUser;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * <h2>Pattern 5: Facade Pattern — {@code DealCheckoutFacade}</h2>
 *
 * <p><strong>GoF Participant:</strong> {@code Facade} — provides a unified, high-level API
 * ({@link #acceptOfferAndLockDeal(long, AuthenticatedUser)} and
 * {@link #completeOrderCheckout(AuthenticatedUser, Map)}) that orchestrates dedicated
 * subsystem components ({@link NegotiationSubsystem}, {@link ListingInventorySubsystem},
 * {@link CartSubsystem}, {@link DirectChatSubsystem}, {@link OrderRecordSubsystem},
 * {@link PaymentGatewayRegistry}, and {@link MarketplaceEventSubject}) inside atomic JDBC
 * transactions.</p>
 */
@Service
public class DealCheckoutFacade {

    private static final Set<String> ALLOWED_DELIVERY_METHODS = Set.of(
            "CAMPUS_MEETUP",
            "LOCAL_COURIER"
    );

    private final NegotiationSubsystem negotiationSubsystem;
    private final ListingInventorySubsystem listingInventorySubsystem;
    private final CartSubsystem cartSubsystem;
    private final DirectChatSubsystem directChatSubsystem;
    private final OrderRecordSubsystem orderRecordSubsystem;
    private final MarketplaceEventSubject marketplaceEventSubject;
    private final PaymentGatewayRegistry paymentGatewayRegistry;

    public DealCheckoutFacade(MarketplaceEventSubject marketplaceEventSubject) {
        this(marketplaceEventSubject, PaymentGatewayRegistry.createDefault());
    }

    public DealCheckoutFacade(
            MarketplaceEventSubject marketplaceEventSubject,
            PaymentGatewayRegistry paymentGatewayRegistry
    ) {
        this(
                new NegotiationSubsystem(),
                new ListingInventorySubsystem(),
                new CartSubsystem(),
                new DirectChatSubsystem(),
                new OrderRecordSubsystem(),
                marketplaceEventSubject,
                paymentGatewayRegistry
        );
    }

    @Autowired
    public DealCheckoutFacade(
            NegotiationSubsystem negotiationSubsystem,
            ListingInventorySubsystem listingInventorySubsystem,
            CartSubsystem cartSubsystem,
            DirectChatSubsystem directChatSubsystem,
            OrderRecordSubsystem orderRecordSubsystem,
            MarketplaceEventSubject marketplaceEventSubject,
            PaymentGatewayRegistry paymentGatewayRegistry
    ) {
        this.negotiationSubsystem = negotiationSubsystem != null ? negotiationSubsystem : new NegotiationSubsystem();
        this.listingInventorySubsystem = listingInventorySubsystem != null ? listingInventorySubsystem : new ListingInventorySubsystem();
        this.cartSubsystem = cartSubsystem != null ? cartSubsystem : new CartSubsystem();
        this.directChatSubsystem = directChatSubsystem != null ? directChatSubsystem : new DirectChatSubsystem();
        this.orderRecordSubsystem = orderRecordSubsystem != null ? orderRecordSubsystem : new OrderRecordSubsystem();
        this.marketplaceEventSubject = marketplaceEventSubject;
        this.paymentGatewayRegistry = paymentGatewayRegistry != null
                ? paymentGatewayRegistry
                : PaymentGatewayRegistry.createDefault();
    }

    /**
     * Atomically accepts a negotiation offer, locks the listing as {@code RESERVED},
     * halts Auto-Drop, rejects rival active sessions, upserts the buyer's cart item,
     * unlocks Direct Chat with an initial system message, and notifies all affected users.
     */
    public Map<String, Object> acceptOfferAndLockDeal(long sessionId, AuthenticatedUser actor) {
        if (actor == null) {
            throw new DealCheckoutException(HttpStatus.UNAUTHORIZED, "Authentication required.");
        }

        long actorId = actor.getUserId();
        Connection conn = null;

        NegotiationSubsystem.LockedSession session;
        List<NegotiationSubsystem.RivalSession> rivalSessions;

        try {
            conn = DatabasePool.getInstance().getConnection();
            conn.setAutoCommit(false);

            session = negotiationSubsystem.lockSessionForAcceptance(conn, sessionId);
            validateSessionAcceptance(session, actorId);

            // 1. Mark session ACCEPTED and record offer round
            negotiationSubsystem.markSessionAccepted(conn, sessionId, actorId, session.roundCount(), session.agreedPrice());

            // 2. Lock listing as RESERVED & halt Auto-Drop
            listingInventorySubsystem.reserveListingAndHaltAutoDrop(conn, session.listingId());

            // 3. Reject all rival PENDING / COUNTERED sessions on the same listing
            rivalSessions = negotiationSubsystem.rejectRivalSessions(
                    conn, session.listingId(), sessionId, session.sellerId(), "REJECTED"
            );

            // 4. Upsert matched buyer's cart_items & clear stale rival cart entries
            cartSubsystem.upsertAcceptedDealCartItem(
                    conn, session.buyerId(), session.listingId(), session.agreedPrice(), sessionId
            );

            // 5. Insert initial unlock message into direct_chat_messages
            directChatSubsystem.postDealUnlockMessage(
                    conn, sessionId, actorId, session.agreedPrice(), session.listingTitle()
            );

            conn.commit();
        } catch (DealCheckoutException ex) {
            rollbackQuietly(conn);
            throw ex;
        } catch (Exception ex) {
            rollbackQuietly(conn);
            throw new DealCheckoutException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Failed to accept offer and lock deal.",
                    ex
            );
        } finally {
            closeQuietly(conn);
        }

        // 6. Notify buyer, seller, and rival bidders outside the JDBC lock
        Map<String, Object> acceptedPayload = new LinkedHashMap<>();
        acceptedPayload.put("userIds", List.of(session.buyerId(), session.sellerId()));
        acceptedPayload.put("listingId", session.listingId());
        acceptedPayload.put("sessionId", sessionId);
        acceptedPayload.put("listingTitle", session.listingTitle());
        acceptedPayload.put("agreedPrice", session.agreedPrice());
        marketplaceEventSubject.notifyObservers("OFFER_ACCEPTED", acceptedPayload);

        for (NegotiationSubsystem.RivalSession rival : rivalSessions) {
            notifyRivalRejected(
                    rival.buyerId(),
                    session.listingId(),
                    rival.sessionId(),
                    session.listingTitle(),
                    rival.offerAmount(),
                    "Another offer on this listing was accepted."
            );
        }

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("success", true);
        resp.put("message", "Offer accepted! Deal locked, cart updated, and Direct Chat unlocked.");
        resp.put("session_id", sessionId);
        resp.put("sessionId", sessionId);
        resp.put("listing_id", session.listingId());
        resp.put("listingId", session.listingId());
        resp.put("listing_status", "RESERVED");
        resp.put("session_status", "ACCEPTED");
        resp.put("agreed_price", session.agreedPrice());
        resp.put("agreedPrice", session.agreedPrice());
        resp.put("buyer_id", session.buyerId());
        resp.put("seller_id", session.sellerId());
        resp.put("rejectedRivalsCount", rivalSessions.size());
        resp.put("chatUrl", "/dashboard/messages/" + sessionId);
        return resp;
    }

    /**
     * Atomically completes checkout for the buyer's selected cart items (or all cart items),
     * handling both negotiated {@code RESERVED} deals and direct-buy {@code AVAILABLE} listings.
     */
    public Map<String, Object> completeOrderCheckout(
            AuthenticatedUser buyer,
            Map<String, Object> checkoutRequest
    ) {
        if (buyer == null) {
            throw new DealCheckoutException(HttpStatus.UNAUTHORIZED, "Authentication required.");
        }

        Map<String, Object> req = checkoutRequest != null ? checkoutRequest : Map.of();

        String rawPayment = firstNonBlank(req, "paymentMethod", "payment_method");
        String paymentMethod = rawPayment != null ? rawPayment.toUpperCase(Locale.ROOT) : "CASH_ON_HANDOVER";
        final PaymentGateway paymentGateway;
        try {
            paymentGateway = paymentGatewayRegistry.resolve(paymentMethod);
        } catch (IllegalArgumentException ex) {
            throw new DealCheckoutException(HttpStatus.BAD_REQUEST, ex.getMessage());
        }

        String deliveryMethod = validateDeliveryMethod(firstNonBlank(req, "deliveryMethod", "delivery_method"));
        String shippingAddress = validateShippingAddress(firstNonBlank(req, "shippingAddress", "shipping_address"));

        List<Long> requestedListingIds = extractListingIds(req);
        List<Map<String, Object>> createdOrders = new ArrayList<>();
        List<RejectedNotificationInfo> rivalNotifications = new ArrayList<>();

        long buyerId = buyer.getUserId();
        Connection conn = null;

        try {
            conn = DatabasePool.getInstance().getConnection();
            conn.setAutoCommit(false);

            Map<Long, CartSubsystem.CartRow> cartByListingId = cartSubsystem.loadLockedCartByListingId(conn, buyerId);
            List<Long> targetListingIds = !requestedListingIds.isEmpty()
                    ? requestedListingIds
                    : new ArrayList<>(cartByListingId.keySet());

            if (targetListingIds.isEmpty()) {
                throw new DealCheckoutException(
                        HttpStatus.BAD_REQUEST,
                        "Your cart is empty. Add at least one item before checking out."
                );
            }

            for (long listingId : targetListingIds) {
                ListingInventorySubsystem.LockedListing listing = listingInventorySubsystem.lockListing(conn, listingId);

                if (listing.sellerId() == buyerId) {
                    throw new DealCheckoutException(
                            HttpStatus.BAD_REQUEST,
                            "You cannot purchase your own listing (\"" + listing.title() + "\")."
                    );
                }

                orderRecordSubsystem.assertNoExistingOrder(conn, listingId, listing.title());

                if ("SOLD".equalsIgnoreCase(listing.listingStatus())
                        || "HIDDEN".equalsIgnoreCase(listing.listingStatus())) {
                    throw new DealCheckoutException(
                            HttpStatus.CONFLICT,
                            "\"" + listing.title() + "\" is no longer available (" + listing.listingStatus() + ")."
                    );
                }

                NegotiationSubsystem.AcceptedSession accepted = negotiationSubsystem.findAcceptedSession(conn, listingId, buyerId);
                if ("RESERVED".equalsIgnoreCase(listing.listingStatus()) && accepted == null) {
                    throw new DealCheckoutException(
                            HttpStatus.CONFLICT,
                            "\"" + listing.title() + "\" is currently reserved for another buyer."
                    );
                }

                CartSubsystem.CartRow cartRow = cartByListingId.get(listingId);
                Long finalSessionId = accepted != null
                        ? accepted.sessionId()
                        : (cartRow != null ? cartRow.sessionId() : null);

                double finalAgreedPrice = resolveFinalAgreedPrice(accepted, cartRow, listing.askingPrice());

                String invoiceNumber = orderRecordSubsystem.generateUniqueInvoiceNumber(conn);
                PaymentReceipt paymentReceipt = paymentGateway.charge(invoiceNumber, finalAgreedPrice, buyerId, req);
                String paymentStatus = paymentReceipt.paymentStatus();

                long orderId = orderRecordSubsystem.insertTransactionOrder(
                        conn,
                        invoiceNumber,
                        listingId,
                        buyerId,
                        listing.sellerId(),
                        finalSessionId,
                        finalAgreedPrice,
                        paymentMethod,
                        paymentStatus,
                        deliveryMethod,
                        shippingAddress
                );

                listingInventorySubsystem.reserveListingAndHaltAutoDrop(conn, listingId);

                long excludeSession = finalSessionId != null ? finalSessionId : -1L;
                List<NegotiationSubsystem.RivalSession> rejected = negotiationSubsystem.rejectRivalSessions(
                        conn, listingId, excludeSession, listing.sellerId(), "REJECTED"
                );
                for (NegotiationSubsystem.RivalSession r : rejected) {
                    rivalNotifications.add(new RejectedNotificationInfo(
                            r.buyerId(), listingId, r.sessionId(), listing.title(), r.offerAmount()
                    ));
                }

                cartSubsystem.clearListingFromCarts(conn, listingId);

                createdOrders.add(buildOrderMap(
                        orderId,
                        invoiceNumber,
                        listingId,
                        listing.title(),
                        buyerId,
                        listing.sellerId(),
                        finalSessionId,
                        finalAgreedPrice,
                        paymentMethod,
                        paymentStatus,
                        paymentReceipt,
                        deliveryMethod,
                        shippingAddress
                ));
            }

            conn.commit();
        } catch (DealCheckoutException ex) {
            rollbackQuietly(conn);
            throw ex;
        } catch (Exception ex) {
            rollbackQuietly(conn);
            throw new DealCheckoutException(
                    HttpStatus.INTERNAL_SERVER_ERROR,
                    "Failed to complete checkout.",
                    ex
            );
        } finally {
            closeQuietly(conn);
        }

        for (RejectedNotificationInfo info : rivalNotifications) {
            notifyRivalRejected(
                    info.buyerId(),
                    info.listingId(),
                    info.sessionId(),
                    info.listingTitle(),
                    info.offerAmount(),
                    "This listing was purchased at full asking price."
            );
        }

        Map<String, Object> primaryOrder = createdOrders.get(0);
        String primaryInvoice = String.valueOf(primaryOrder.get("invoice_number"));

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("success", true);
        resp.put("message", "Order placed successfully.");
        resp.put("invoice_number", primaryInvoice);
        resp.put("invoiceNumber", primaryInvoice);
        resp.put("order", primaryOrder);
        resp.put("orders", createdOrders);
        return resp;
    }

    private void validateSessionAcceptance(NegotiationSubsystem.LockedSession session, long actorId) {
        boolean isBuyer = actorId == session.buyerId();
        boolean isSeller = actorId == session.sellerId();
        if (!isBuyer && !isSeller) {
            throw new DealCheckoutException(
                    HttpStatus.FORBIDDEN,
                    "You are not authorized to accept this negotiation session."
            );
        }
        if ("ACCEPTED".equalsIgnoreCase(session.sessionStatus())) {
            throw new DealCheckoutException(HttpStatus.CONFLICT, "This offer has already been accepted.");
        }
        if (!"PENDING".equalsIgnoreCase(session.sessionStatus())
                && !"COUNTERED".equalsIgnoreCase(session.sessionStatus())) {
            throw new DealCheckoutException(
                    HttpStatus.BAD_REQUEST,
                    "Cannot accept a negotiation session with status " + session.sessionStatus() + "."
            );
        }
        if (!"AVAILABLE".equalsIgnoreCase(session.listingStatus())) {
            throw new DealCheckoutException(
                    HttpStatus.CONFLICT,
                    "This listing is no longer available (" + session.listingStatus() + ")."
            );
        }
        if (session.lastOfferedById() == actorId) {
            throw new DealCheckoutException(
                    HttpStatus.BAD_REQUEST,
                    "You cannot accept your own offer. Wait for the counterparty to respond."
            );
        }
    }

    private static String validateDeliveryMethod(String rawDelivery) {
        String deliveryMethod = rawDelivery != null ? rawDelivery.toUpperCase(Locale.ROOT) : "CAMPUS_MEETUP";
        if (!ALLOWED_DELIVERY_METHODS.contains(deliveryMethod)) {
            throw new DealCheckoutException(
                    HttpStatus.BAD_REQUEST,
                    "Invalid deliveryMethod. Allowed: CAMPUS_MEETUP, LOCAL_COURIER."
            );
        }
        return deliveryMethod;
    }

    private static String validateShippingAddress(String shippingAddress) {
        if (shippingAddress == null || shippingAddress.length() < 4) {
            throw new DealCheckoutException(
                    HttpStatus.BAD_REQUEST,
                    "Please enter a valid meetup spot or delivery address (at least 4 characters)."
            );
        }
        if (shippingAddress.length() > 255) {
            throw new DealCheckoutException(
                    HttpStatus.BAD_REQUEST,
                    "Shipping address cannot exceed 255 characters."
            );
        }
        return shippingAddress;
    }

    private static double resolveFinalAgreedPrice(
            NegotiationSubsystem.AcceptedSession accepted,
            CartSubsystem.CartRow cartRow,
            double askingPrice
    ) {
        if (accepted != null) {
            return accepted.offerAmount();
        }
        if (cartRow != null && cartRow.sessionId() != null) {
            return cartRow.agreedPrice();
        }
        return askingPrice;
    }

    private void notifyRivalRejected(
            long buyerId,
            long listingId,
            long sessionId,
            String listingTitle,
            double offerAmount,
            String reason
    ) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("userId", buyerId);
        payload.put("listingId", listingId);
        payload.put("sessionId", sessionId);
        payload.put("listingTitle", listingTitle);
        payload.put("offerAmount", offerAmount);
        payload.put("reason", reason);
        marketplaceEventSubject.notifyObservers("OFFER_REJECTED", payload);
    }

    private static Map<String, Object> buildOrderMap(
            long orderId,
            String invoiceNumber,
            long listingId,
            String listingTitle,
            long buyerId,
            long sellerId,
            Long finalSessionId,
            double finalAgreedPrice,
            String paymentMethod,
            String paymentStatus,
            PaymentReceipt paymentReceipt,
            String deliveryMethod,
            String shippingAddress
    ) {
        Map<String, Object> orderMap = new LinkedHashMap<>();
        orderMap.put("order_id", orderId);
        orderMap.put("orderId", orderId);
        orderMap.put("invoice_number", invoiceNumber);
        orderMap.put("invoiceNumber", invoiceNumber);
        orderMap.put("listing_id", listingId);
        orderMap.put("listingId", listingId);
        orderMap.put("listing_title", listingTitle);
        orderMap.put("listingTitle", listingTitle);
        orderMap.put("buyer_id", buyerId);
        orderMap.put("seller_id", sellerId);
        orderMap.put("session_id", finalSessionId);
        orderMap.put("sessionId", finalSessionId);
        orderMap.put("final_agreed_price", finalAgreedPrice);
        orderMap.put("finalAgreedPrice", finalAgreedPrice);
        orderMap.put("payment_method", paymentMethod);
        orderMap.put("paymentMethod", paymentMethod);
        orderMap.put("payment_status", paymentStatus);
        orderMap.put("paymentStatus", paymentStatus);
        orderMap.put("payment_reference", paymentReceipt.transactionReference());
        orderMap.put("paymentReference", paymentReceipt.transactionReference());
        orderMap.put("payment_gateway", paymentReceipt.gatewayName());
        orderMap.put("paymentGateway", paymentReceipt.gatewayName());
        orderMap.put("delivery_method", deliveryMethod);
        orderMap.put("deliveryMethod", deliveryMethod);
        orderMap.put("delivery_status", "PROCESSING");
        orderMap.put("deliveryStatus", "PROCESSING");
        orderMap.put("shipping_address", shippingAddress);
        orderMap.put("shippingAddress", shippingAddress);
        return orderMap;
    }

    private static List<Long> extractListingIds(Map<String, Object> req) {
        Set<Long> ids = new LinkedHashSet<>();
        Object rawList = firstValue(req, "listingIds", "listing_ids");
        if (rawList instanceof Collection<?> coll) {
            for (Object item : coll) {
                Long id = toLong(item);
                if (id != null && id > 0L) {
                    ids.add(id);
                }
            }
        }
        if (ids.isEmpty()) {
            Long singleId = toLong(firstValue(req, "listingId", "listing_id"));
            if (singleId != null && singleId > 0L) {
                ids.add(singleId);
            }
        }
        return new ArrayList<>(ids);
    }

    private static Object firstValue(Map<String, Object> map, String... keys) {
        for (String key : keys) {
            if (map.containsKey(key) && map.get(key) != null) {
                return map.get(key);
            }
        }
        return null;
    }

    private static String firstNonBlank(Map<String, Object> map, String... keys) {
        for (String key : keys) {
            Object val = map.get(key);
            if (val != null) {
                String s = val.toString().trim();
                if (!s.isEmpty()) {
                    return s;
                }
            }
        }
        return null;
    }

    private static Long toLong(Object val) {
        if (val == null) {
            return null;
        }
        if (val instanceof Number num) {
            return num.longValue();
        }
        try {
            return Long.parseLong(val.toString().trim());
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static void rollbackQuietly(Connection conn) {
        if (conn != null) {
            try {
                conn.rollback();
            } catch (SQLException ignored) {
                // Best-effort rollback
            }
        }
    }

    private static void closeQuietly(Connection conn) {
        if (conn != null) {
            try {
                conn.setAutoCommit(true);
            } catch (SQLException ignored) {
                // Ignore
            }
            try {
                conn.close();
            } catch (SQLException ignored) {
                // Ignore
            }
        }
    }

    private record RejectedNotificationInfo(
            long buyerId,
            long listingId,
            long sessionId,
            String listingTitle,
            double offerAmount
    ) {
    }

    /**
     * Domain exception carrying an HTTP status code for deal-lock and checkout errors.
     */
    public static class DealCheckoutException extends RuntimeException {
        private final HttpStatus status;

        public DealCheckoutException(HttpStatus status, String message) {
            super(message);
            this.status = status != null ? status : HttpStatus.BAD_REQUEST;
        }

        public DealCheckoutException(HttpStatus status, String message, Throwable cause) {
            super(message, cause);
            this.status = status != null ? status : HttpStatus.INTERNAL_SERVER_ERROR;
        }

        public HttpStatus getStatus() {
            return status;
        }
    }
}
