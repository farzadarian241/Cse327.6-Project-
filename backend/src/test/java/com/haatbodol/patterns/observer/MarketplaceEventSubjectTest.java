package com.haatbodol.patterns.observer;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class MarketplaceEventSubjectTest {

    @Test
    void subscribesDeduplicatesAndNotifiesObservers() {
        MarketplaceEventSubject subject = new MarketplaceEventSubject();
        List<String> receivedEvents = new ArrayList<>();

        MarketplaceObserver customObserver = (eventType, payload) ->
                receivedEvents.add(eventType + ":" + payload.get("listingId"));
        MarketplaceObserver mockObserver = mock(MarketplaceObserver.class);

        subject.subscribe(customObserver);
        subject.subscribe(customObserver); // duplicate ignored
        subject.subscribe(mockObserver);
        subject.subscribe(null);

        assertEquals(2, subject.getObservers().size());

        Map<String, Object> payload = Map.of("listingId", 42L, "userId", 9L);
        subject.notifyObservers("PRICE_DROP", payload);

        assertEquals(List.of("PRICE_DROP:42"), receivedEvents);
        verify(mockObserver, times(1)).update("PRICE_DROP", payload);
    }

    @Test
    void unsubscribesObserverAndStopsNotificationsToIt() {
        MarketplaceEventSubject subject = new MarketplaceEventSubject();
        MarketplaceObserver observerA = mock(MarketplaceObserver.class);
        MarketplaceObserver observerB = mock(MarketplaceObserver.class);

        subject.subscribe(observerA);
        subject.subscribe(observerB);
        subject.unsubscribe(observerA);

        assertEquals(1, subject.getObservers().size());

        Map<String, Object> payload = Map.of("listingId", 77L);
        subject.notifyObservers("OFFER_RECEIVED", payload);

        verify(observerA, never()).update(eq("OFFER_RECEIVED"), anyMap());
        verify(observerB, times(1)).update("OFFER_RECEIVED", payload);
    }

    @Test
    void isolatesObserverFailuresAndIgnoresBlankEventTypes() {
        MarketplaceEventSubject subject = new MarketplaceEventSubject();
        MarketplaceObserver failingObserver = mock(MarketplaceObserver.class);
        MarketplaceObserver healthyObserver = mock(MarketplaceObserver.class);

        doThrow(new RuntimeException("Simulated failure"))
                .when(failingObserver).update(eq("OFFER_ACCEPTED"), anyMap());

        subject.subscribe(failingObserver);
        subject.subscribe(healthyObserver);

        subject.notifyObservers("OFFER_ACCEPTED", null);
        verify(healthyObserver, times(1)).update("OFFER_ACCEPTED", Map.of());

        subject.notifyObservers("   ", Map.of("listingId", 1L));
        subject.notifyObservers(null, Map.of("listingId", 1L));
        verify(healthyObserver, times(1)).update(eq("OFFER_ACCEPTED"), anyMap());
        assertTrue(subject.getObservers().contains(healthyObserver));
    }
}
