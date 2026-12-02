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
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * <h2>Pattern 3: Observer Pattern — {@code EmailGatewayObserver}</h2>
 *
 * <p><strong>GoF Participant:</strong> {@code ConcreteObserver} — formats and logs
 * simulated email dispatches via {@link NotificationFactory} so local XAMPP runs avoid
 * external SMTP failures while keeping full multi-channel Observer auditability.</p>
 */
@Component
public class EmailGatewayObserver implements MarketplaceObserver {

    private static final Logger log = LoggerFactory.getLogger(EmailGatewayObserver.class);

    private static final String USER_EMAIL_SQL =
            "SELECT user_id, email FROM users WHERE user_id = ? LIMIT 1";

    private static final String WATCHLIST_EMAILS_SQL = """
            SELECT DISTINCT u.user_id, u.email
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
            log.warn("EmailGatewayObserver skipped unsupported event type: {}", eventType);
            return;
        }

        List<Recipient> recipients = resolveRecipients(normalizedType, safePayload);
        if (recipients.isEmpty()) {
            MarketplaceNotification fallback = creator.createNotification(safePayload, "EMAIL");
            log.info("[SIMULATED EMAIL] type={} | subject=\"{}\" | body=\"{}\" | actionUrl={}",
                    fallback.getNotificationType(),
                    fallback.getTitle(),
                    fallback.getMessageBody(),
                    fallback.getActionUrl());
            return;
        }

        for (Recipient recipient : recipients) {
            Map<String, Object> perUserPayload = new LinkedHashMap<>(safePayload);
            if (recipient.userId != null) {
                perUserPayload.put("userId", recipient.userId);
            }
            MarketplaceNotification emailNotif = creator.createNotification(perUserPayload, "EMAIL");
            log.info("[SIMULATED EMAIL] to={} (userId={}) | type={} | subject=\"{}\" | body=\"{}\" | actionUrl={}",
                    recipient.email,
                    recipient.userId,
                    emailNotif.getNotificationType(),
                    emailNotif.getTitle(),
                    emailNotif.getMessageBody(),
                    emailNotif.getActionUrl());
        }
    }

    private List<Recipient> resolveRecipients(String normalizedType, Map<String, Object> payload) {
        Set<Long> userIds = new LinkedHashSet<>();
        Long explicitUserId = toLong(firstValue(payload, "userId", "user_id", "recipientId", "recipient_id"));
        if (explicitUserId != null && explicitUserId > 0L) {
            userIds.add(explicitUserId);
        }
        Object userIdsObj = firstValue(payload, "userIds", "user_ids", "recipientIds");
        if (userIdsObj instanceof Collection<?> coll) {
            for (Object item : coll) {
                Long id = toLong(item);
                if (id != null && id > 0L) {
                    userIds.add(id);
                }
            }
        }

        String explicitEmail = firstNonBlank(payload, "email", "recipientEmail", "recipient_email");
        List<Recipient> recipients = new ArrayList<>();

        if (!userIds.isEmpty()) {
            for (Long uid : userIds) {
                String resolvedEmail = lookupEmailByUserId(uid);
                recipients.add(new Recipient(uid, resolvedEmail != null ? resolvedEmail : ("user-" + uid + "@haatbodol.local")));
            }
            return recipients;
        }

        if (explicitEmail != null) {
            recipients.add(new Recipient(null, explicitEmail));
            return recipients;
        }

        if (NotificationCreator.TYPE_PRICE_DROP.equals(normalizedType)) {
            Long listingId = toLong(firstValue(payload, "listingId", "listing_id"));
            if (listingId != null && listingId > 0L) {
                try (Connection conn = DatabasePool.getInstance().getConnection();
                     PreparedStatement ps = conn.prepareStatement(WATCHLIST_EMAILS_SQL)) {
                    ps.setLong(1, listingId);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            recipients.add(new Recipient(rs.getLong("user_id"), rs.getString("email")));
                        }
                    }
                } catch (Exception ex) {
                    log.debug("Could not resolve watchlist emails for listing {}: {}", listingId, ex.getMessage());
                }
            }
        }

        return recipients;
    }

    private String lookupEmailByUserId(long userId) {
        try (Connection conn = DatabasePool.getInstance().getConnection();
             PreparedStatement ps = conn.prepareStatement(USER_EMAIL_SQL)) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getString("email");
                }
            }
        } catch (Exception ex) {
            log.debug("Could not look up email for user {}: {}", userId, ex.getMessage());
        }
        return null;
    }

    private record Recipient(Long userId, String email) {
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
}
