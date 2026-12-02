package com.haatbodol.patterns.decorator;

import com.haatbodol.model.ListingDto;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ListingDecoratorPipelineTest {

    private ListingDto sampleListing() {
        ListingDto dto = new ListingDto();
        dto.setListingId(101L);
        dto.setSellerId(7L);
        dto.setTitle("Dell XPS 13");
        dto.setCategory("Electronic Devices");
        dto.setOriginalPrice(100000.0);
        dto.setCurrentAskingPrice(80000.0);
        dto.setAgeInMonths(12);
        dto.setItemCondition("Like New");
        dto.setPickupLocation("BUET Cafeteria");
        dto.setListingStatus("AVAILABLE");
        dto.setAutoDropEnabled(true);
        dto.setIsHalted(false);
        dto.setDropPercentage(10.0);
        dto.setMinReservePrice(75000.0);
        dto.setIsCampusVerified(true);
        return dto;
    }

    @Test
    @SuppressWarnings("unchecked")
    void savingsBadgeRequiresAtLeastTenPercentDiscount() {
        ListingDto twentyPercentOff = sampleListing();
        ListingPresentationComponent decorated = new SavingsBadgeDecorator(new BaseListingComponent(twentyPercentOff));
        Map<String, Object> decorators = decorated.getDecorators();

        Map<String, Object> badge = (Map<String, Object>) decorators.get("savingsBadge");
        assertNotNull(badge);
        assertEquals("Save 20% off retail", badge.get("label"));
        assertEquals(20L, badge.get("percentage"));
        assertEquals(20000L, badge.get("amount"));

        Map<String, Object> pricingMeta = (Map<String, Object>) decorators.get("pricingMeta");
        assertTrue((Boolean) pricingMeta.get("isDiscounted"));
        assertEquals(20000L, pricingMeta.get("savingsAmount"));

        // Exact 10% boundary produces badge
        ListingDto exactTen = sampleListing();
        exactTen.setOriginalPrice(1000.0);
        exactTen.setCurrentAskingPrice(900.0);
        Map<String, Object> exactBadge = (Map<String, Object>) new SavingsBadgeDecorator(new BaseListingComponent(exactTen))
                .getDecorators().get("savingsBadge");
        assertNotNull(exactBadge);
        assertEquals(10L, exactBadge.get("percentage"));

        // Below 10% (5% off) omits badge while keeping pricingMeta
        ListingDto fivePercentOff = sampleListing();
        fivePercentOff.setOriginalPrice(1000.0);
        fivePercentOff.setCurrentAskingPrice(950.0);
        Map<String, Object> lowDecorators = new SavingsBadgeDecorator(new BaseListingComponent(fivePercentOff)).getDecorators();
        assertNull(lowDecorators.get("savingsBadge"));
        Map<String, Object> lowPricingMeta = (Map<String, Object>) lowDecorators.get("pricingMeta");
        assertFalse((Boolean) lowPricingMeta.get("isDiscounted"));
        assertEquals(5L, lowPricingMeta.get("savingsPercentage"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void autoDropCountdownUsesDynamicDropPercentageAndFloorCheck() {
        // Active auto-drop with 10% drop on 80,000 (72,000) clamped to minReservePrice 75,000
        ListingDto clamped = sampleListing();
        clamped.setNextDropAt(Instant.now().plus(5, ChronoUnit.HOURS).plusSeconds(600).toString());

        Map<String, Object> decorators = new AutoDropCountdownDecorator(new BaseListingComponent(clamped)).getDecorators();
        Map<String, Object> badge = (Map<String, Object>) decorators.get("autoDropBadge");
        Map<String, Object> auctionMeta = (Map<String, Object>) decorators.get("auctionMeta");

        assertNotNull(badge);
        assertTrue((Boolean) badge.get("active"));
        assertEquals(75000.0, badge.get("nextDropPrice"));
        assertEquals(10.0, badge.get("dropPercentage"));
        assertTrue(String.valueOf(badge.get("label")).startsWith("Drops 10% in "));
        assertEquals(75000.0, auctionMeta.get("nextDropPrice"));

        // Unclamped drop with multi-day countdown
        ListingDto unclamped = sampleListing();
        unclamped.setCurrentAskingPrice(10000.0);
        unclamped.setDropPercentage(12.5);
        unclamped.setMinReservePrice(5000.0);
        unclamped.setNextDropAt(Instant.now().plus(50, ChronoUnit.HOURS).plusSeconds(600).toString());

        Map<String, Object> multiDayBadge = (Map<String, Object>) new AutoDropCountdownDecorator(new BaseListingComponent(unclamped))
                .getDecorators().get("autoDropBadge");
        assertEquals(8750.0, multiDayBadge.get("nextDropPrice"));
        assertTrue(String.valueOf(multiDayBadge.get("label")).contains("Drops 12.5% in 2d"));

        // Halted or disabled auto-drop sets badge to null and auctionMeta.active to false
        ListingDto halted = sampleListing();
        halted.setIsHalted(true);
        Map<String, Object> haltedDecorators = new AutoDropCountdownDecorator(new BaseListingComponent(halted)).getDecorators();
        assertNull(haltedDecorators.get("autoDropBadge"));
        assertFalse((Boolean) ((Map<String, Object>) haltedDecorators.get("auctionMeta")).get("active"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void campusVerifiedDecoratorAttachesOrOmitsBadge() {
        ListingDto verified = sampleListing();
        verified.setIsCampusVerified(true);
        Map<String, Object> verifiedBadge = (Map<String, Object>) new CampusVerifiedDecorator(new BaseListingComponent(verified))
                .getDecorators().get("campusVerifiedBadge");
        assertNotNull(verifiedBadge);
        assertEquals("Campus Verified Seller", verifiedBadge.get("label"));
        assertEquals(true, verifiedBadge.get("verified"));

        ListingDto unverified = sampleListing();
        unverified.setIsCampusVerified(false);
        assertNull(new CampusVerifiedDecorator(new BaseListingComponent(unverified))
                .getDecorators().get("campusVerifiedBadge"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void pipelineComposesAllDecoratorsWithoutMutatingInputDto() {
        assertNull(ListingDecoratorPipeline.decorate(null));

        ListingDto dto = sampleListing();
        assertTrue(new BaseListingComponent(dto).getDecorators().isEmpty());
        dto.setImageUrl(null);
        dto.setNextDropAt(Instant.now().minus(1, ChronoUnit.HOURS).toString());

        Map<String, Object> result = ListingDecoratorPipeline.decorate(dto);
        assertNotNull(result);
        assertEquals("/uploads/defaults/laptop.jpg", result.get("image_url"));
        assertNull(dto.getImageUrl());

        Map<String, Object> decorators = (Map<String, Object>) result.get("decorators");
        assertNotNull(decorators.get("savingsBadge"));
        assertNotNull(decorators.get("autoDropBadge"));
        assertNotNull(decorators.get("campusVerifiedBadge"));
        assertNotNull(decorators.get("pricingMeta"));
        assertNotNull(decorators.get("auctionMeta"));

        List<Map<String, Object>> batch = ListingDecoratorPipeline.decorateAll(java.util.Arrays.asList(dto, null));
        assertEquals(1, batch.size());
        assertTrue(ListingDecoratorPipeline.decorateAll(null).isEmpty());
    }
}
