package com.haatbodol.patterns.singleton;

import com.haatbodol.patterns.factory.NotificationFactory;
import com.haatbodol.patterns.observer.MarketplaceEventSubject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * <h2>Pattern 1B: Singleton Pattern — {@code AutoDropScheduler}</h2>
 *
 * <p><strong>GoF Classification:</strong> Creational Pattern (Singleton)</p>
 * <p><strong>GoF Participant:</strong> {@code Singleton} — uses a true {@code private}
 * constructor, thread-safe Double-Checked Locking {@link #getInstance()}, and an
 * {@link AtomicBoolean} mutex lock so scheduled 60-second ticks and manual Admin triggers
 * never execute overlapping Dutch Auction price-reduction cycles.</p>
 */
@Component
public class AutoDropScheduler {

    private static final Logger log = LoggerFactory.getLogger(AutoDropScheduler.class);
    private static final double DEFAULT_DROP_PERCENTAGE = 5.0;
    private static final int DEFAULT_INTERVAL_HOURS = 168;

    private static final String FIND_DUE_LISTINGS_SQL = """
            SELECT p.listing_id
            FROM product_listings p
            INNER JOIN auto_drop_configs adc ON p.listing_id = adc.listing_id
            WHERE p.listing_status = 'AVAILABLE'
              AND p.auto_drop_enabled = 1
              AND adc.is_halted = 0
              AND adc.next_drop_at <= NOW()
            ORDER BY adc.next_drop_at ASC
            """;

    private static final String LOCK_DUE_LISTING_SQL = """
            SELECT
                p.listing_id,
                p.seller_id,
                p.title,
                CAST(p.current_asking_price AS DOUBLE) AS current_asking_price,
                CAST(adc.min_reserve_price AS DOUBLE) AS min_reserve_price,
                CAST(adc.drop_percentage AS DOUBLE) AS drop_percentage,
                adc.interval_hours
            FROM product_listings p
            INNER JOIN auto_drop_configs adc ON p.listing_id = adc.listing_id
            WHERE p.listing_id = ?
              AND p.listing_status = 'AVAILABLE'
              AND p.auto_drop_enabled = 1
              AND adc.is_halted = 0
              AND adc.next_drop_at <= NOW()
            FOR UPDATE
            """;

    private static final String UPDATE_LISTING_PRICE_SQL = """
            UPDATE product_listings
            SET current_asking_price = ?, updated_at = NOW()
            WHERE listing_id = ?
            """;

    private static final String UPDATE_AUTODROP_CONFIG_SQL = """
            UPDATE auto_drop_configs
            SET last_drop_at = NOW(),
                next_drop_at = DATE_ADD(NOW(), INTERVAL ? HOUR),
                is_halted = ?
            WHERE listing_id = ?
            """;

    private static volatile AutoDropScheduler instance;

    private final AtomicBoolean isRunning = new AtomicBoolean(false);
    private volatile MarketplaceEventSubject eventSubject;

    /**
     * True private constructor preventing external instantiation via {@code new AutoDropScheduler()}.
     */
    private AutoDropScheduler() {
        this.eventSubject = MarketplaceEventSubject.createDefault();
        synchronized (AutoDropScheduler.class) {
            if (instance == null) {
                instance = this;
            }
        }
    }

    /**
     * Global access point returning the unique {@link AutoDropScheduler} instance
     * via thread-safe Double-Checked Locking.
     */
    public static AutoDropScheduler getInstance() {
        if (instance == null) {
            synchronized (AutoDropScheduler.class) {
                if (instance == null) {
                    instance = new AutoDropScheduler();
                }
            }
        }
        return instance;
    }

    /**
     * Injects the Spring-managed {@link MarketplaceEventSubject} bean so scheduled and
     * manual Admin triggers broadcast through the active Spring Observer pipeline.
     */
    @Autowired
    public void setEventSubject(MarketplaceEventSubject eventSubject) {
        if (eventSubject != null) {
            this.eventSubject = eventSubject;
            if (instance != null && instance != this) {
                instance.eventSubject = eventSubject;
            }
        }
    }

    /**
     * Periodic background tick running every 60 seconds after an initial 60-second startup delay.
     */
    @Scheduled(fixedDelay = 60000, initialDelay = 60000)
    public void scheduledAutoDropCycle() {
        runDueDrops();
    }

    /**
     * Evaluates all due Auto-Drop Dutch Auction listings, reduces prices by {@code drop_percentage}
     * (clamped at {@code min_reserve_price}), advances {@code next_drop_at}, commits each transaction,
     * and dispatches {@code PRICE_DROP} notifications to watchlisted buyers via {@link MarketplaceEventSubject}.
     *
     * @return structured execution summary containing {@code processedCount}, {@code droppedCount},
     * {@code haltedCount}, and {@code details}
     */
    public Map<String, Object> runDueDrops() {
        if (!isRunning.compareAndSet(false, true)) {
            Map<String, Object> skipped = new LinkedHashMap<>();
            skipped.put("success", true);
            skipped.put("skipped", true);
            skipped.put("processedCount", 0);
            skipped.put("droppedCount", 0);
            skipped.put("haltedCount", 0);
            skipped.put("details", List.of());
            skipped.put("executedAt", Instant.now().toString());
            skipped.put("message", "Auto-Drop cycle is already in progress.");
            return skipped;
        }

        int processedCount = 0;
        int droppedCount = 0;
        int haltedCount = 0;
        List<Map<String, Object>> details = new ArrayList<>();

        try {
            List<Long> dueListingIds = fetchDueListingIds();
            for (Long listingId : dueListingIds) {
                DropOutcome outcome = processSingleDueListing(listingId);
                if (outcome == null) {
                    continue;
                }
                processedCount++;
                if (outcome.dropped) {
                    droppedCount++;
                }
                if (outcome.halted) {
                    haltedCount++;
                }
                details.add(outcome.detailMap);

                if (outcome.eventPayload != null) {
                    getActiveEventSubject().notifyObservers(
                            NotificationFactory.TYPE_PRICE_DROP,
                            outcome.eventPayload
                    );
                }
            }

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("success", true);
            result.put("skipped", false);
            result.put("processedCount", processedCount);
            result.put("droppedCount", droppedCount);
            result.put("haltedCount", haltedCount);
            result.put("details", details);
            result.put("executedAt", Instant.now().toString());
            result.put("message", String.format(
                    "Auto-Drop cycle complete: processed %d due listing(s), dropped %d price(s), halted %d at reserve floor.",
                    processedCount,
                    droppedCount,
                    haltedCount
            ));
            return result;
        } finally {
            isRunning.set(false);
        }
    }

    private List<Long> fetchDueListingIds() {
        List<Long> ids = new ArrayList<>();
        try (Connection conn = DatabasePool.getInstance().getConnection();
             PreparedStatement ps = conn.prepareStatement(FIND_DUE_LISTINGS_SQL);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                ids.add(rs.getLong("listing_id"));
            }
        } catch (SQLException ex) {
            log.error("Failed to query due Auto-Drop listings: {}", ex.getMessage(), ex);
        }
        return ids;
    }

    private DropOutcome processSingleDueListing(long listingId) {
        Connection conn = null;
        try {
            conn = DatabasePool.getInstance().getConnection();
            conn.setAutoCommit(false);

            long sellerId;
            String title;
            double currentPrice;
            double minReservePrice;
            double dropPercentage;
            int intervalHours;

            try (PreparedStatement lockPs = conn.prepareStatement(LOCK_DUE_LISTING_SQL)) {
                lockPs.setLong(1, listingId);
                try (ResultSet rs = lockPs.executeQuery()) {
                    if (!rs.next()) {
                        conn.rollback();
                        return null;
                    }
                    sellerId = rs.getLong("seller_id");
                    title = rs.getString("title");
                    currentPrice = getDouble(rs, "current_asking_price", 0.0);
                    minReservePrice = getDouble(rs, "min_reserve_price", 0.0);
                    double rawPct = getDouble(rs, "drop_percentage", DEFAULT_DROP_PERCENTAGE);
                    dropPercentage = rawPct > 0.0 ? rawPct : DEFAULT_DROP_PERCENTAGE;
                    int rawHours = rs.getInt("interval_hours");
                    intervalHours = rawHours > 0 ? rawHours : DEFAULT_INTERVAL_HOURS;
                }
            }

            double factor = Math.max(0.0, 1.0 - (dropPercentage / 100.0));
            double rawNewPrice = Math.round(currentPrice * factor * 100.0) / 100.0;
            boolean floorReached = rawNewPrice <= minReservePrice;
            double newPrice = floorReached ? minReservePrice : rawNewPrice;
            boolean dropped = newPrice < currentPrice;

            if (dropped) {
                try (PreparedStatement pricePs = conn.prepareStatement(UPDATE_LISTING_PRICE_SQL)) {
                    pricePs.setDouble(1, newPrice);
                    pricePs.setLong(2, listingId);
                    pricePs.executeUpdate();
                }
            }

            try (PreparedStatement cfgPs = conn.prepareStatement(UPDATE_AUTODROP_CONFIG_SQL)) {
                cfgPs.setInt(1, intervalHours);
                cfgPs.setInt(2, floorReached ? 1 : 0);
                cfgPs.setLong(3, listingId);
                cfgPs.executeUpdate();
            }

            conn.commit();

            Map<String, Object> detail = new LinkedHashMap<>();
            detail.put("listingId", listingId);
            detail.put("title", title);
            detail.put("oldPrice", currentPrice);
            detail.put("newPrice", newPrice);
            detail.put("minReservePrice", minReservePrice);
            detail.put("dropPercentage", dropPercentage);
            detail.put("dropped", dropped);
            detail.put("halted", floorReached);

            Map<String, Object> eventPayload = null;
            if (dropped) {
                eventPayload = new LinkedHashMap<>();
                eventPayload.put("listingId", listingId);
                eventPayload.put("sellerId", sellerId);
                eventPayload.put("listingTitle", title);
                eventPayload.put("oldPrice", currentPrice);
                eventPayload.put("newPrice", newPrice);
                eventPayload.put("minReservePrice", minReservePrice);
                eventPayload.put("dropPercentage", dropPercentage);
                eventPayload.put("halted", floorReached);
            }

            log.info("Auto-Drop processed listing #{} (\"{}\"): {} -> {} (halted={})",
                    listingId, title, currentPrice, newPrice, floorReached);

            return new DropOutcome(dropped, floorReached, detail, eventPayload);
        } catch (SQLException ex) {
            if (conn != null) {
                try {
                    conn.rollback();
                } catch (SQLException ignored) {
                    // Best-effort rollback
                }
            }
            log.error("Failed processing Auto-Drop for listing #{}: {}", listingId, ex.getMessage(), ex);
            return null;
        } finally {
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
    }

    private MarketplaceEventSubject getActiveEventSubject() {
        MarketplaceEventSubject subject = this.eventSubject;
        if (subject == null) {
            subject = MarketplaceEventSubject.createDefault();
            this.eventSubject = subject;
        }
        return subject;
    }

    private static double getDouble(ResultSet rs, String column, double fallback) throws SQLException {
        Object obj = rs.getObject(column);
        if (obj == null) {
            return fallback;
        }
        if (obj instanceof BigDecimal bd) {
            return bd.doubleValue();
        }
        if (obj instanceof Number num) {
            return num.doubleValue();
        }
        try {
            return Double.parseDouble(obj.toString());
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    @Override
    protected Object clone() throws CloneNotSupportedException {
        throw new CloneNotSupportedException("Cloning of Singleton AutoDropScheduler is prohibited.");
    }

    private record DropOutcome(
            boolean dropped,
            boolean halted,
            Map<String, Object> detailMap,
            Map<String, Object> eventPayload
    ) {
    }
}
