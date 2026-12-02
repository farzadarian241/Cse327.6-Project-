package com.haatbodol.patterns.observer;

import com.haatbodol.patterns.factory.MarketplaceNotification;
import com.haatbodol.patterns.factory.NotificationCreator;
import com.haatbodol.patterns.factory.NotificationFactoryRegistry;
import com.haatbodol.patterns.singleton.DatabasePool;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * <h2>Pattern 3: Observer Pattern — {@code InAppNotificationObserver}</h2>
 *
 * <p><strong>GoF Participant:</strong> {@code ConcreteObserver} — builds typed
 * {@link MarketplaceNotification} objects via {@link NotificationFactory} and persists
 * {@code IN_APP} alert records into MySQL {@code notifications} via {@link DatabasePool}.</p>
 *
 * <p>For {@code PRICE_DROP} / {@code PRICE_DROPPED} events without an explicit {@code userId},
 * automatically resolves all users who watchlisted the target {@code listingId}.</p>
 */
@Component
public class InAppNotificationObserver implements MarketplaceObserver {

    private static final Logger log = LoggerFactory.getLogger(InAppNotificationObserver.class);

    private static final String INSERT_NOTIFICATION_SQL = """
            INSERT INTO notifications (
                user_id,
                listing_id,
                notification_type,
                delivery_channel,
                title,
                message_body,
                action_url,
                is_read,
                sent_at
            ) VALUES (?, ?, ?, 'IN_APP', ?, ?, ?, 0, NOW())
            """;

    private static final String WATCHLIST_USERS_SQL = """
            SELECT DISTINCT w.user_id
            FROM watchlist_items w
            INNER JOIN users u ON w.user_id = u.user_id
            WHERE w.listing_id = ? AND u.account_status = 'ACTIVE'
            """;

    @Override
    public void update(String eventType, Map<String, Object> payload) {
        if (eventType == null || eventType.isBlank()) {
            return;
        }
        Map<String, Object> safePayload = payload != null ? payload : Map.of();
        String normalizedType;
        NotificationCreator creator;
        try {
            normalizedType = NotificationCreator.normalizeType(eventType);
            creator = NotificationFactoryRegistry.getInstance().getCreator(normalizedType);
        } catch (IllegalArgumentException ex) {
            log.warn("Ignoring unsupported notification event type: {}", eventType);
            return;
        }

        List<Long> recipientIds = resolveRecipientUserIds(normalizedType, safePayload);
        if (recipientIds.isEmpty()) {
            log.debug("No recipient user IDs found for event {}", normalizedType);
            return;
        }

        try (Connection conn = DatabasePool.getInstance().getConnection();
             PreparedStatement ps = conn.prepareStatement(INSERT_NOTIFICATION_SQL)) {

            for (Long recipientId : recipientIds) {
                Map<String, Object> perUserPayload = new LinkedHashMap<>(safePayload);
                perUserPayload.put("userId", recipientId);
                MarketplaceNotification notification = creator.createNotification(perUserPayload, "IN_APP");

                ps.setLong(1, recipientId);
                if (notification.getListingId() != null) {
                    ps.setLong(2, notification.getListingId());
                } else {
                    ps.setNull(2, Types.BIGINT);
                }
                ps.setString(3, notification.getNotificationType());
                ps.setString(4, notification.getTitle());
                ps.setString(5, notification.getMessageBody());
                ps.setString(6, notification.getActionUrl());
                ps.addBatch();
            }

            ps.executeBatch();
            log.info("Persisted {} IN_APP notification(s) for event {}", recipientIds.size(), normalizedType);
        } catch (SQLException ex) {
            log.error("Failed to persist IN_APP notification(s) for event {}: {}", normalizedType, ex.getMessage(), ex);
        }
    }

    private List<Long> resolveRecipientUserIds(String normalizedType, Map<String, Object> payload) {
        Set<Long> recipients = new LinkedHashSet<>();

        Long explicitUserId = toLong(firstValue(payload, "userId", "user_id", "recipientId", "recipient_id"));
        if (explicitUserId != null && explicitUserId > 0L) {
            recipients.add(explicitUserId);
        }

        Object userIdsObj = firstValue(payload, "userIds", "user_ids", "recipientIds");
        if (userIdsObj instanceof Collection<?> coll) {
            for (Object item : coll) {
                Long id = toLong(item);
                if (id != null && id > 0L) {
                    recipients.add(id);
                }
            }
        }

        if (recipients.isEmpty() && NotificationCreator.TYPE_PRICE_DROP.equals(normalizedType)) {
            Long listingId = toLong(firstValue(payload, "listingId", "listing_id"));
            if (listingId != null && listingId > 0L) {
                try (Connection conn = DatabasePool.getInstance().getConnection();
                     PreparedStatement ps = conn.prepareStatement(WATCHLIST_USERS_SQL)) {
                    ps.setLong(1, listingId);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            recipients.add(rs.getLong("user_id"));
                        }
                    }
                } catch (SQLException ex) {
                    log.error("Failed to look up watchlist users for listing {}: {}", listingId, ex.getMessage(), ex);
                }
            }
        }

        return new ArrayList<>(recipients);
    }

    private static Object firstValue(Map<String, Object> map, String... keys) {
        for (String key : keys) {
            if (map.containsKey(key) && map.get(key) != null) {
                return map.get(key);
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
}
