package com.haatbodol.patterns.proxy;

import com.haatbodol.patterns.singleton.DatabasePool;
import com.haatbodol.security.AuthenticatedUser;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.http.HttpStatus;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ListingAccessProxyTest {

    private Map<String, Object> rawListing(long listingId, long sellerId, String status) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("listing_id", listingId);
        map.put("seller_id", sellerId);
        map.put("listing_status", status);
        map.put("campus_area", "BUET Campus");
        map.put("seller_phone", "+8801711223344");
        map.put("seller_address", "Ahsanullah Hall, Room 312");
        map.put("seller_email", "seller@buet.ac.bd");
        return map;
    }

    @Test
    void masksContactDetailsForUnauthenticatedAndNonMatchedUsers() {
        ListingAccessService realService = mock(ListingAccessService.class);
        ListingAccessProxy proxy = new ListingAccessProxy(realService);

        when(realService.getListingDetail(10L, null))
                .thenReturn(rawListing(10L, 5L, "AVAILABLE"));
        Map<String, Object> guestView = proxy.getListingDetail(10L, null);

        assertEquals(ListingAccessProxy.MASKED_PHONE_LABEL, guestView.get("seller_phone"));
        assertEquals("BUET Campus (Exact address hidden until offer accepted)", guestView.get("seller_address"));
        assertNull(guestView.get("seller_email"));
        assertEquals(false, guestView.get("contact_unlocked"));
        assertEquals(false, guestView.get("is_owner"));
        assertEquals(false, guestView.get("can_manage"));

        AuthenticatedUser otherUser = new AuthenticatedUser(99L, "other@du.ac.bd", "BUYER", "USER");
        when(realService.getListingDetail(10L, otherUser))
                .thenReturn(rawListing(10L, 5L, "AVAILABLE"));
        Map<String, Object> otherView = proxy.getListingDetail(10L, otherUser);

        assertEquals(ListingAccessProxy.MASKED_PHONE_LABEL, otherView.get("seller_phone"));
        assertNull(otherView.get("seller_email"));
        assertEquals(false, otherView.get("contact_unlocked"));
    }

    @Test
    void unmasksContactDetailsForListingOwner() {
        ListingAccessService realService = mock(ListingAccessService.class);
        ListingAccessProxy proxy = new ListingAccessProxy(realService);
        AuthenticatedUser owner = new AuthenticatedUser(5L, "seller@buet.ac.bd", "SELLER", "USER");

        when(realService.getListingDetail(10L, owner))
                .thenReturn(rawListing(10L, 5L, "AVAILABLE"));

        Map<String, Object> ownerView = proxy.getListingDetail(10L, owner);
        assertEquals("+8801711223344", ownerView.get("seller_phone"));
        assertEquals("Ahsanullah Hall, Room 312", ownerView.get("seller_address"));
        assertEquals("seller@buet.ac.bd", ownerView.get("seller_email"));
        assertEquals(true, ownerView.get("is_owner"));
        assertEquals(true, ownerView.get("can_manage"));
        assertEquals(true, ownerView.get("contact_unlocked"));
    }

    @Test
    void unmasksContactDetailsForMatchedBuyerAndVerifiedAdmin() throws Exception {
        ListingAccessService realService = mock(ListingAccessService.class);
        ListingAccessProxy proxy = new ListingAccessProxy(realService);

        DatabasePool mockPool = mock(DatabasePool.class);
        Connection mockConn = mock(Connection.class);
        PreparedStatement mockPs = mock(PreparedStatement.class);
        ResultSet mockRs = mock(ResultSet.class);

        when(mockPool.getConnection()).thenReturn(mockConn);
        when(mockConn.prepareStatement(anyString())).thenReturn(mockPs);
        when(mockPs.executeQuery()).thenReturn(mockRs);

        try (MockedStatic<DatabasePool> poolStatic = mockStatic(DatabasePool.class)) {
            poolStatic.when(DatabasePool::getInstance).thenReturn(mockPool);

            // Matched buyer on RESERVED listing (first query finds accepted negotiation)
            AuthenticatedUser matchedBuyer = new AuthenticatedUser(22L, "buyer@bracu.edu.bd", "BUYER", "USER");
            when(realService.getListingDetail(10L, matchedBuyer))
                    .thenReturn(rawListing(10L, 5L, "RESERVED"));
            when(mockRs.next()).thenReturn(true);

            Map<String, Object> matchedView = proxy.getListingDetail(10L, matchedBuyer);
            assertEquals("+8801711223344", matchedView.get("seller_phone"));
            assertEquals("Ahsanullah Hall, Room 312", matchedView.get("seller_address"));
            assertEquals("seller@buet.ac.bd", matchedView.get("seller_email"));
            assertEquals(true, matchedView.get("contact_unlocked"));
            assertEquals(false, matchedView.get("is_owner"));
            assertEquals(false, matchedView.get("can_manage"));

            // Unmatched user on RESERVED listing remains masked
            AuthenticatedUser unmatchedBuyer = new AuthenticatedUser(23L, "stranger@bracu.edu.bd", "BUYER", "USER");
            when(realService.getListingDetail(10L, unmatchedBuyer))
                    .thenReturn(rawListing(10L, 5L, "RESERVED"));
            when(mockRs.next()).thenReturn(false);

            Map<String, Object> unmatchedView = proxy.getListingDetail(10L, unmatchedBuyer);
            assertEquals(ListingAccessProxy.MASKED_PHONE_LABEL, unmatchedView.get("seller_phone"));
            assertFalse((Boolean) unmatchedView.get("contact_unlocked"));

            // Verified active ADMIN sees unmasked details and can manage
            AuthenticatedUser admin = new AuthenticatedUser(1L, "admin@haatbodol.com", "BUYER", "ADMIN");
            when(realService.getListingDetail(10L, admin))
                    .thenReturn(rawListing(10L, 5L, "HIDDEN"));
            when(mockRs.next()).thenReturn(true);
            when(mockRs.getString("account_type")).thenReturn("ADMIN");
            when(mockRs.getString("account_status")).thenReturn("ACTIVE");

            Map<String, Object> adminView = proxy.getListingDetail(10L, admin);
            assertEquals("+8801711223344", adminView.get("seller_phone"));
            assertTrue((Boolean) adminView.get("contact_unlocked"));
            assertTrue((Boolean) adminView.get("can_manage"));
        }
    }

    @Test
    void hidesHiddenListingsFromNonOwnersAndNonAdmins() {
        ListingAccessService realService = mock(ListingAccessService.class);
        ListingAccessProxy proxy = new ListingAccessProxy(realService);
        AuthenticatedUser nonOwner = new AuthenticatedUser(99L, "buyer@du.ac.bd", "BUYER", "USER");

        when(realService.getListingDetail(10L, nonOwner))
                .thenReturn(rawListing(10L, 5L, "HIDDEN"));

        ListingAccessException ex = assertThrows(
                ListingAccessException.class,
                () -> proxy.getListingDetail(10L, nonOwner)
        );
        assertEquals(HttpStatus.NOT_FOUND, ex.getStatus());
    }

    @Test
    void enforcesAuthenticationAndOwnershipOnUpdateAndDelete() throws Exception {
        ListingAccessService realService = mock(ListingAccessService.class);
        ListingAccessProxy proxy = new ListingAccessProxy(realService);
        Map<String, Object> updates = Map.of("title", "Updated Title");

        // Unauthenticated -> 401
        ListingAccessException unauthUpdate = assertThrows(
                ListingAccessException.class,
                () -> proxy.updateListing(10L, updates, null)
        );
        assertEquals(HttpStatus.UNAUTHORIZED, unauthUpdate.getStatus());

        ListingAccessException unauthDelete = assertThrows(
                ListingAccessException.class,
                () -> proxy.deleteListing(10L, null)
        );
        assertEquals(HttpStatus.UNAUTHORIZED, unauthDelete.getStatus());
        verify(realService, never()).updateListing(anyLong(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
        verify(realService, never()).deleteListing(anyLong(), org.mockito.ArgumentMatchers.any());

        // Mock DB returning seller_id = 5 for listing 10
        DatabasePool mockPool = mock(DatabasePool.class);
        Connection mockConn = mock(Connection.class);
        PreparedStatement mockPs = mock(PreparedStatement.class);
        ResultSet mockRs = mock(ResultSet.class);

        when(mockPool.getConnection()).thenReturn(mockConn);
        when(mockConn.prepareStatement(anyString())).thenReturn(mockPs);
        when(mockPs.executeQuery()).thenReturn(mockRs);
        when(mockRs.next()).thenReturn(true);
        when(mockRs.getLong("seller_id")).thenReturn(5L);

        try (MockedStatic<DatabasePool> poolStatic = mockStatic(DatabasePool.class)) {
            poolStatic.when(DatabasePool::getInstance).thenReturn(mockPool);

            AuthenticatedUser nonOwner = new AuthenticatedUser(99L, "intruder@du.ac.bd", "BUYER", "USER");

            ListingAccessException forbiddenUpdate = assertThrows(
                    ListingAccessException.class,
                    () -> proxy.updateListing(10L, updates, nonOwner)
            );
            assertEquals(HttpStatus.FORBIDDEN, forbiddenUpdate.getStatus());

            ListingAccessException forbiddenDelete = assertThrows(
                    ListingAccessException.class,
                    () -> proxy.deleteListing(10L, nonOwner)
            );
            assertEquals(HttpStatus.FORBIDDEN, forbiddenDelete.getStatus());

            verify(realService, never()).updateListing(anyLong(), org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
            verify(realService, never()).deleteListing(anyLong(), org.mockito.ArgumentMatchers.any());

            // Owner succeeds
            AuthenticatedUser owner = new AuthenticatedUser(5L, "seller@buet.ac.bd", "SELLER", "USER");
            when(realService.updateListing(eq(10L), eq(updates), eq(owner)))
                    .thenReturn(rawListing(10L, 5L, "AVAILABLE"));

            Map<String, Object> updated = proxy.updateListing(10L, updates, owner);
            assertEquals("+8801711223344", updated.get("seller_phone"));
            verify(realService).updateListing(10L, updates, owner);

            proxy.deleteListing(10L, owner);
            verify(realService).deleteListing(10L, owner);
        }
    }
}
