package com.haatbodol.patterns.decorator;

import com.haatbodol.model.ListingDto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * <h2>Pattern 8: Decorator Pattern — {@code AutoDropCountdownDecorator}</h2>
 *
 * <p><strong>GoF Participant:</strong> {@code ConcreteDecorator} — computes the next
 * scheduled Dutch auction price using {@code listing.getDropPercentage()}
 * ({@code max(min_reserve_price, round(current * (1 - dropPercentage / 100)))})
 * and a human-readable countdown label ({@code "Drops X% in Xd Yh"},
 * {@code "Drops X% in Xh"}, or {@code "Drops X% Soon"}) whenever
 * {@code auto_drop_enabled} is true and {@code is_halted} is false.</p>
 */
public class AutoDropCountdownDecorator extends ListingPresentationDecorator {

    private static final double DEFAULT_DROP_PERCENTAGE = 5.0;
    private static final DateTimeFormatter MYSQL_DATETIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    public AutoDropCountdownDecorator(ListingPresentationComponent wrappedComponent) {
        super(wrappedComponent);
    }

    @Override
    public Map<String, Object> getDecorators() {
        Map<String, Object> decorators = super.getDecorators();
        ListingDto listing = getBaseListing();
        boolean isAutoDropActive = Boolean.TRUE.equals(listing.getAutoDropEnabled())
                && !Boolean.TRUE.equals(listing.getIsHalted());
        double currentPrice = listing.getCurrentAskingPrice() != null ? listing.getCurrentAskingPrice() : 0.0;
        double minReserve = listing.getMinReservePrice() != null ? listing.getMinReservePrice() : 0.0;
        double dropPercentage = (listing.getDropPercentage() != null && listing.getDropPercentage() > 0.0)
                ? listing.getDropPercentage()
                : DEFAULT_DROP_PERCENTAGE;
        double dropMultiplier = Math.max(0.0, 1.0 - (dropPercentage / 100.0));
        String pctLabel = formatPercentage(dropPercentage);

        if (!isAutoDropActive) {
            decorators.put("autoDropBadge", null);

            Map<String, Object> inactiveMeta = new LinkedHashMap<>();
            inactiveMeta.put("active", false);
            inactiveMeta.put("currentPrice", currentPrice);
            inactiveMeta.put("nextDropPrice", null);
            inactiveMeta.put("dropPercentage", dropPercentage);
            inactiveMeta.put("nextDropAt", null);
            inactiveMeta.put("hoursRemaining", null);
            inactiveMeta.put("minReservePrice", minReserve);
            inactiveMeta.put("formattedNextDropPrice", null);
            decorators.put("auctionMeta", inactiveMeta);
            return decorators;
        }

        double nextDropPrice = Math.max(minReserve, Math.round(currentPrice * dropMultiplier));
        Long hoursRemaining = null;
        String label = "Drops " + pctLabel + "% Soon";

        Instant dropInstant = parseTimestamp(listing.getNextDropAt());
        if (dropInstant != null) {
            long diffMs = dropInstant.toEpochMilli() - System.currentTimeMillis();
            if (diffMs <= 0L) {
                hoursRemaining = 0L;
                label = "Drops " + pctLabel + "% Soon";
            } else {
                long hours = Math.max(1L, Math.round(diffMs / 3_600_000.0));
                hoursRemaining = hours;
                long days = hours / 24L;
                long remHours = hours % 24L;

                if (days > 0L) {
                    label = remHours > 0L
                            ? "Drops " + pctLabel + "% in " + days + "d " + remHours + "h"
                            : "Drops " + pctLabel + "% in " + days + "d";
                } else {
                    label = "Drops " + pctLabel + "% in " + hours + "h";
                }
            }
        }

        Map<String, Object> autoDropBadge = new LinkedHashMap<>();
        autoDropBadge.put("label", label);
        autoDropBadge.put("nextDropPrice", nextDropPrice);
        autoDropBadge.put("hoursRemaining", hoursRemaining);
        autoDropBadge.put("dropPercentage", dropPercentage);
        autoDropBadge.put("active", true);

        Map<String, Object> auctionMeta = new LinkedHashMap<>();
        auctionMeta.put("active", true);
        auctionMeta.put("currentPrice", currentPrice);
        auctionMeta.put("nextDropPrice", nextDropPrice);
        auctionMeta.put("dropPercentage", dropPercentage);
        auctionMeta.put("nextDropAt", listing.getNextDropAt());
        auctionMeta.put("hoursRemaining", hoursRemaining);
        auctionMeta.put("minReservePrice", minReserve);
        auctionMeta.put("formattedNextDropPrice", formatTaka(nextDropPrice));

        decorators.put("autoDropBadge", autoDropBadge);
        decorators.put("auctionMeta", auctionMeta);
        return decorators;
    }

    private static String formatPercentage(double pct) {
        if (Math.abs(pct - Math.rint(pct)) < 1e-9) {
            return String.valueOf(Math.round(pct));
        }
        return BigDecimal.valueOf(pct).stripTrailingZeros().toPlainString();
    }

    /**
     * Parses ISO-8601 instants, offset date-times, and MySQL {@code DATETIME} strings safely.
     */
    private static Instant parseTimestamp(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        try {
            return Instant.parse(trimmed);
        } catch (DateTimeParseException ignored) {
            // Try OffsetDateTime next
        }
        try {
            return OffsetDateTime.parse(trimmed).toInstant();
        } catch (DateTimeParseException ignored) {
            // Try LocalDateTime (ISO or MySQL space-separated)
        }
        try {
            return LocalDateTime.parse(trimmed).toInstant(ZoneOffset.UTC);
        } catch (DateTimeParseException ignored) {
            // Try MySQL DATETIME format yyyy-MM-dd HH:mm:ss
        }
        try {
            return LocalDateTime.parse(trimmed, MYSQL_DATETIME_FORMAT).toInstant(ZoneOffset.UTC);
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }
}
