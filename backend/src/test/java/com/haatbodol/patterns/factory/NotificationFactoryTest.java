package com.haatbodol.patterns.factory;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NotificationFactoryTest {

    @Test
    void createsPriceDropNotificationAndHandlesPriceDroppedAlias() {
        Map<String, Object> payload = Map.of(
                "userId", 11L,
                "listingId", 205L,
                "listingTitle", "Sony WH-1000XM4",
                "oldPrice", 25000.0,
                "newPrice", 22500.0,
                "dropPercentage", 10.0
        );

        MarketplaceNotification canonical = NotificationFactory.createNotification("PRICE_DROP", payload);
        assertInstanceOf(PriceDropNotification.class, canonical);
        assertEquals("PRICE_DROP", canonical.getNotificationType());
        assertEquals("IN_APP", canonical.getDeliveryChannel());
        assertEquals("/listings/205", canonical.getActionUrl());
        assertEquals(11L, canonical.getUserId());
        assertEquals(205L, canonical.getListingId());
        assertTrue(canonical.getTitle().contains("10%"));

        MarketplaceNotification alias = NotificationFactory.createNotification("price_dropped", payload, "email");
        assertInstanceOf(PriceDropNotification.class, alias);
        assertEquals("PRICE_DROP", alias.getNotificationType());
        assertEquals("EMAIL", alias.getDeliveryChannel());
        assertEquals("/listings/205", alias.getActionUrl());
    }

    @Test
    void createsOfferReceivedCounteredAcceptedRejectedAndModerationNotifications() {
        MarketplaceNotification received = NotificationFactory.createNotification(
                "OFFER_RECEIVED",
                Map.of("userId", 2L, "listingId", 40L, "listingTitle", "Study Desk", "offerAmount", 4200, "buyerName", "Rafiq"),
                "IN_APP"
        );
        assertInstanceOf(OfferNotification.class, received);
        assertEquals("OFFER_RECEIVED", received.getNotificationType());
        assertEquals("/dashboard", received.getActionUrl());
        assertTrue(received.getMessageBody().contains("Rafiq"));

        MarketplaceNotification countered = NotificationFactory.createNotification(
                "OFFER_COUNTERED",
                Map.of("userId", 3L, "listingId", 40L, "listingTitle", "Study Desk", "offerAmount", 4600, "roundNumber", 2, "actorName", "Tariq"),
                "EMAIL"
        );
        assertInstanceOf(OfferNotification.class, countered);
        assertEquals("OFFER_COUNTERED", countered.getNotificationType());
        assertEquals("EMAIL", countered.getDeliveryChannel());
        assertEquals("/dashboard", countered.getActionUrl());
        assertTrue(countered.getTitle().contains("Round 2/3"));

        MarketplaceNotification accepted = NotificationFactory.createNotification(
                "OFFER_ACCEPTED",
                Map.of("userId", 3L, "listingId", 40L, "sessionId", 88L, "listingTitle", "Study Desk", "agreedPrice", 4500),
                "IN_APP"
        );
        assertInstanceOf(DealLockedNotification.class, accepted);
        assertEquals("OFFER_ACCEPTED", accepted.getNotificationType());
        assertEquals("/dashboard/messages/88", accepted.getActionUrl());
        assertTrue(accepted.getMessageBody().contains("Direct Chat"));

        MarketplaceNotification rejected = NotificationFactory.createNotification(
                "OFFER_REJECTED",
                Map.of("userId", 3L, "listingId", 40L, "listingTitle", "Study Desk", "offerAmount", 3000, "reason", "Too low"),
                "IN_APP"
        );
        assertInstanceOf(OfferNotification.class, rejected);
        assertEquals("OFFER_REJECTED", rejected.getNotificationType());
        assertEquals("/listings/40", rejected.getActionUrl());
        assertTrue(rejected.getMessageBody().contains("Too low"));

        MarketplaceNotification moderated = NotificationFactory.createNotification(
                "LISTING_MODERATED",
                Map.of("userId", 2L, "listingId", 40L, "listingTitle", "Study Desk", "reason", "Policy violation"),
                "IN_APP"
        );
        assertInstanceOf(ModerationNotification.class, moderated);
        assertEquals("LISTING_MODERATED", moderated.getNotificationType());
        assertEquals("/dashboard", moderated.getActionUrl());
        assertTrue(moderated.getMessageBody().contains("Policy violation"));
    }

    @Test
    void supportsDirectFactoryHelpersChannelDefaultsAndRejectsInvalidTypes() {
        MarketplaceNotification direct = NotificationFactory.createOfferAcceptedNotification(
                7L, 55L, null, "Mechanical Keyboard", 3500.0
        );
        assertInstanceOf(DealLockedNotification.class, direct);
        assertEquals("/dashboard", direct.getActionUrl());
        assertEquals("IN_APP", direct.getDeliveryChannel());
        assertEquals(7L, direct.toMap().get("user_id"));

        MarketplaceNotification unknownChannel = NotificationFactory.createNotification(
                "LISTING_MODERATED",
                Map.of("userId", 7L, "listingId", 55L),
                "SMS"
        );
        assertEquals("IN_APP", unknownChannel.getDeliveryChannel());

        assertThrows(IllegalArgumentException.class, () -> NotificationFactory.createNotification(null, Map.of()));
        assertThrows(IllegalArgumentException.class, () -> NotificationFactory.createNotification("   ", Map.of()));
        assertThrows(IllegalArgumentException.class, () -> NotificationFactory.createNotification("UNKNOWN_EVENT", Map.of()));
    }

    @Test
    void concreteCreatorsAndSingletonRegistryImplementFactoryMethodPattern() {
        NotificationFactoryRegistry registry1 = NotificationFactoryRegistry.getInstance();
        NotificationFactoryRegistry registry2 = NotificationFactoryRegistry.getInstance();
        assertSame(registry1, registry2);

        assertInstanceOf(PriceDropNotificationCreator.class, registry1.getCreator("PRICE_DROP"));
        assertInstanceOf(PriceDropNotificationCreator.class, registry1.getCreator("price_dropped"));
        assertInstanceOf(OfferReceivedNotificationCreator.class, registry1.getCreator("OFFER_RECEIVED"));
        assertInstanceOf(OfferCounteredNotificationCreator.class, registry1.getCreator("OFFER_COUNTERED"));
        assertInstanceOf(OfferAcceptedNotificationCreator.class, registry1.getCreator("OFFER_ACCEPTED"));
        assertInstanceOf(OfferRejectedNotificationCreator.class, registry1.getCreator("OFFER_REJECTED"));
        assertInstanceOf(ModerationNotificationCreator.class, registry1.getCreator("LISTING_MODERATED"));

        NotificationCreator creator = new PriceDropNotificationCreator();
        MarketplaceNotification product = creator.createNotification(
                Map.of("userId", 9L, "listingId", 12L, "listingTitle", "iPad", "oldPrice", 30000, "newPrice", 27000)
        );
        assertInstanceOf(PriceDropNotification.class, product);
        assertEquals("IN_APP", product.getDeliveryChannel());
    }
}
