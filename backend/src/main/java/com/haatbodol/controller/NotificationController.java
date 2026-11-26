package com.haatbodol.controller;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.haatbodol.patterns.singleton.DatabasePool;
import com.haatbodol.security.AuthenticatedUser;
import com.haatbodol.security.JwtService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * REST Controller for authenticated user notifications ({@code /api/notifications}).
 */
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private static final String LIST_NOTIFICATIONS_SQL = """
            SELECT
                notification_id,
                user_id,
                listing_id,
                notification_type,
                delivery_channel,
                title,
                message_body,
                action_url,
                is_read,
                sent_at
            FROM notifications
            WHERE user_id = ?
            ORDER BY sent_at DESC, notification_id DESC
            LIMIT 50
            """;

    private static final String COUNT_UNREAD_SQL = """
            SELECT COUNT(*) AS unread_count
            FROM notifications
            WHERE user_id = ? AND is_read = 0
            """;

    private final JwtService jwtService;
    private final ObjectMapper objectMapper;

    public NotificationController(JwtService jwtService, ObjectMapper objectMapper) {
        this.jwtService = jwtService;
        this.objectMapper = objectMapper;
    }

    /**
     * GET /api/notifications
     * Returns notifications ordered by {@code sent_at DESC} and {@code unreadCount}
     * for the currently authenticated user.
     */
    @GetMapping
    public ResponseEntity<Map<String, Object>> getNotifications(HttpServletRequest request) {
        AuthenticatedUser authUser = jwtService.extractAuthenticatedUser(request);
        if (authUser == null) {
            return errorResponse(HttpStatus.UNAUTHORIZED, "Authentication required.");
        }

        try (Connection conn = DatabasePool.getInstance().getConnection()) {
            List<Map<String, Object>> notifications = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(LIST_NOTIFICATIONS_SQL)) {
                ps.setLong(1, authUser.getUserId());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        notifications.add(mapNotificationRow(rs));
                    }
                }
            }

            long unreadCount = fetchUnreadCount(conn, authUser.getUserId());

            Map<String, Object> resp = new LinkedHashMap<>();
            resp.put("success", true);
            resp.put("notifications", notifications);
            resp.put("unreadCount", unreadCount);
            return ResponseEntity.ok(resp);
        } catch (Exception ex) {
            return errorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to retrieve notifications.");
        }
    }

    /**
     * PATCH /api/notifications
     * Marks a single notification ({@code { notificationId }}) or all notifications
     * ({@code { markAllRead: true }}) as read for the authenticated user.
     */
    @PatchMapping
    public ResponseEntity<Map<String, Object>> updateNotificationReadState(HttpServletRequest request) {
        AuthenticatedUser authUser = jwtService.extractAuthenticatedUser(request);
        if (authUser == null) {
            return errorResponse(HttpStatus.UNAUTHORIZED, "Authentication required.");
        }

        Map<String, Object> body;
        try {
            body = readJsonBody(request);
        } catch (IOException ex) {
            return errorResponse(HttpStatus.BAD_REQUEST, "Invalid JSON request body.");
        }
        if (body == null || body.isEmpty()) {
            return errorResponse(HttpStatus.BAD_REQUEST, "Provide notificationId or markAllRead: true.");
        }

        boolean markAll = parseBoolean(firstValue(body, "markAllRead", "mark_all_read"));
        Long notificationId = toLong(firstValue(body, "notificationId", "notification_id"));

        if (!markAll && notificationId == null) {
            return errorResponse(HttpStatus.BAD_REQUEST, "Provide notificationId or markAllRead: true.");
        }

        try (Connection conn = DatabasePool.getInstance().getConnection()) {
            if (markAll) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE notifications SET is_read = 1 WHERE user_id = ? AND is_read = 0")) {
                    ps.setLong(1, authUser.getUserId());
                    ps.executeUpdate();
                }
                long unreadCount = fetchUnreadCount(conn, authUser.getUserId());
                Map<String, Object> resp = new LinkedHashMap<>();
                resp.put("success", true);
                resp.put("unreadCount", unreadCount);
                resp.put("message", "All notifications marked as read.");
                return ResponseEntity.ok(resp);
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE notifications SET is_read = 1 WHERE notification_id = ? AND user_id = ?")) {
                ps.setLong(1, notificationId);
                ps.setLong(2, authUser.getUserId());
                int updated = ps.executeUpdate();
                if (updated == 0) {
                    return errorResponse(HttpStatus.NOT_FOUND, "Notification not found.");
                }
            }

            long unreadCount = fetchUnreadCount(conn, authUser.getUserId());
            Map<String, Object> resp = new LinkedHashMap<>();
            resp.put("success", true);
            resp.put("notificationId", notificationId);
            resp.put("unreadCount", unreadCount);
            resp.put("message", "Notification marked as read.");
            return ResponseEntity.ok(resp);
        } catch (Exception ex) {
            return errorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to update notification status.");
        }
    }

    /**
     * PATCH /api/notifications/{id}/read
     * Convenience endpoint to mark a single notification as read.
     */
    @PatchMapping("/{id}/read")
    public ResponseEntity<Map<String, Object>> markOneRead(
            @PathVariable("id") long notificationId,
            HttpServletRequest request
    ) {
        AuthenticatedUser authUser = jwtService.extractAuthenticatedUser(request);
        if (authUser == null) {
            return errorResponse(HttpStatus.UNAUTHORIZED, "Authentication required.");
        }

        try (Connection conn = DatabasePool.getInstance().getConnection()) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE notifications SET is_read = 1 WHERE notification_id = ? AND user_id = ?")) {
                ps.setLong(1, notificationId);
                ps.setLong(2, authUser.getUserId());
                int updated = ps.executeUpdate();
                if (updated == 0) {
                    return errorResponse(HttpStatus.NOT_FOUND, "Notification not found.");
                }
            }

            long unreadCount = fetchUnreadCount(conn, authUser.getUserId());
            Map<String, Object> resp = new LinkedHashMap<>();
            resp.put("success", true);
            resp.put("notificationId", notificationId);
            resp.put("unreadCount", unreadCount);
            resp.put("message", "Notification marked as read.");
            return ResponseEntity.ok(resp);
        } catch (Exception ex) {
            return errorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to update notification status.");
        }
    }

    /**
     * PATCH /api/notifications/read-all
     * Convenience endpoint to mark all notifications as read.
     */
    @PatchMapping("/read-all")
    public ResponseEntity<Map<String, Object>> markAllRead(HttpServletRequest request) {
        AuthenticatedUser authUser = jwtService.extractAuthenticatedUser(request);
        if (authUser == null) {
            return errorResponse(HttpStatus.UNAUTHORIZED, "Authentication required.");
        }

        try (Connection conn = DatabasePool.getInstance().getConnection()) {
            try (PreparedStatement ps = conn.prepareStatement(
                    "UPDATE notifications SET is_read = 1 WHERE user_id = ? AND is_read = 0")) {
                ps.setLong(1, authUser.getUserId());
                ps.executeUpdate();
            }

            Map<String, Object> resp = new LinkedHashMap<>();
            resp.put("success", true);
            resp.put("unreadCount", 0L);
            resp.put("message", "All notifications marked as read.");
            return ResponseEntity.ok(resp);
        } catch (Exception ex) {
            return errorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to mark all notifications as read.");
        }
    }

    private long fetchUnreadCount(Connection conn, long userId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(COUNT_UNREAD_SQL)) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong("unread_count") : 0L;
            }
        }
    }

    private static Map<String, Object> mapNotificationRow(ResultSet rs) throws SQLException {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("notification_id", rs.getLong("notification_id"));
        row.put("user_id", rs.getLong("user_id"));
        Object listingObj = rs.getObject("listing_id");
        row.put("listing_id", listingObj instanceof Number num ? num.longValue() : null);
        row.put("notification_type", rs.getString("notification_type"));
        row.put("delivery_channel", rs.getString("delivery_channel"));
        row.put("title", rs.getString("title"));
        row.put("message_body", rs.getString("message_body"));
        row.put("action_url", rs.getString("action_url"));
        row.put("is_read", rs.getInt("is_read") == 1);
        Timestamp sentAt = rs.getTimestamp("sent_at");
        row.put("sent_at", sentAt != null ? sentAt.toInstant().toString() : null);
        return row;
    }

    private Map<String, Object> readJsonBody(HttpServletRequest request) throws IOException {
        byte[] bytes = request.getInputStream().readAllBytes();
        String raw = new String(bytes, StandardCharsets.UTF_8).trim();
        if (raw.isEmpty()) {
            return null;
        }
        return objectMapper.readValue(raw, new TypeReference<Map<String, Object>>() {});
    }

    private static Object firstValue(Map<String, Object> map, String... keys) {
        for (String key : keys) {
            if (map.containsKey(key) && map.get(key) != null) {
                return map.get(key);
            }
        }
        return null;
    }

    private static boolean parseBoolean(Object val) {
        if (val instanceof Boolean b) {
            return b;
        }
        if (val instanceof Number n) {
            return n.intValue() != 0;
        }
        if (val != null) {
            String s = val.toString().trim().toLowerCase();
            return "true".equals(s) || "1".equals(s);
        }
        return false;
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

    private static ResponseEntity<Map<String, Object>> errorResponse(HttpStatus status, String message) {
        Map<String, Object> err = new LinkedHashMap<>();
        err.put("error", message);
        err.put("message", message);
        return ResponseEntity.status(status).body(err);
    }
}
