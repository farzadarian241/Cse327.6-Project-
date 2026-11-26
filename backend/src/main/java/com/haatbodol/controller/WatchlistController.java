package com.haatbodol.controller;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.haatbodol.model.ListingDto;
import com.haatbodol.patterns.decorator.ListingDecoratorPipeline;
import com.haatbodol.patterns.singleton.DatabasePool;
import com.haatbodol.security.AuthenticatedUser;
import com.haatbodol.security.JwtService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.io.IOException;
import java.math.BigDecimal;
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
 * REST Controller for user Watchlist management ({@code /api/watchlist}).
 */
@RestController
@RequestMapping("/api/watchlist")
public class WatchlistController {

    private static final String WATCHLIST_SQL = """
            SELECT
                w.watchlist_id,
                w.added_at,
                p.listing_id,
                p.seller_id,
                p.title,
                p.description,
                p.category,
                CAST(p.original_price AS DOUBLE) AS original_price,
                p.age_in_months,
                p.item_condition,
                CAST(p.suggested_min_price AS DOUBLE) AS suggested_min_price,
                CAST(p.suggested_max_price AS DOUBLE) AS suggested_max_price,
                CAST(p.current_asking_price AS DOUBLE) AS current_asking_price,
                p.pickup_location,
                p.listing_status,
                p.is_negotiable,
                p.auto_drop_enabled,
                p.published_at,
                p.updated_at,
                u.full_name AS seller_name,
                CAST(u.average_rating AS DOUBLE) AS seller_rating,
                u.total_reviews AS seller_reviews,
                u.campus_area AS seller_campus_area,
                u.is_campus_verified,
                img.image_url,
                CAST(adc.min_reserve_price AS DOUBLE) AS min_reserve_price,
                CAST(adc.drop_percentage AS DOUBLE) AS drop_percentage,
                adc.next_drop_at,
                adc.is_halted
            FROM watchlist_items w
            INNER JOIN product_listings p ON w.listing_id = p.listing_id
            INNER JOIN users u ON p.seller_id = u.user_id
            LEFT JOIN listing_images img ON p.listing_id = img.listing_id AND img.display_order = 1
            LEFT JOIN auto_drop_configs adc ON p.listing_id = adc.listing_id AND adc.is_halted = 0
            WHERE w.user_id = ? AND p.listing_status <> 'HIDDEN'
            ORDER BY w.added_at DESC, w.watchlist_id DESC
            """;

    private final JwtService jwtService;
    private final ObjectMapper objectMapper;

    public WatchlistController(JwtService jwtService, ObjectMapper objectMapper) {
        this.jwtService = jwtService;
        this.objectMapper = objectMapper;
    }

    /**
     * GET /api/watchlist
     * Returns the authenticated user's watchlisted listings decorated via {@link ListingDecoratorPipeline}.
     */
    @GetMapping
    public ResponseEntity<Map<String, Object>> getWatchlist(HttpServletRequest request) {
        AuthenticatedUser actor = jwtService.extractAuthenticatedUser(request);
        if (actor == null) {
            return errorResponse(HttpStatus.UNAUTHORIZED, "Authentication required.");
        }

        try (Connection conn = DatabasePool.getInstance().getConnection()) {
            List<Map<String, Object>> items = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(WATCHLIST_SQL)) {
                ps.setLong(1, actor.getUserId());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        long watchlistId = rs.getLong("watchlist_id");
                        Timestamp addedAt = rs.getTimestamp("added_at");

                        ListingDto dto = mapListingRow(rs);
                        Map<String, Object> decorated = ListingDecoratorPipeline.decorate(dto);
                        decorated.put("watchlist_id", watchlistId);
                        decorated.put("added_at", addedAt != null ? addedAt.toInstant().toString() : null);
                        items.add(decorated);
                    }
                }
            }

            Map<String, Object> resp = new LinkedHashMap<>();
            resp.put("success", true);
            resp.put("count", items.size());
            resp.put("items", items);
            resp.put("watchlist", items);
            return ResponseEntity.ok(resp);
        } catch (Exception ex) {
            return errorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to retrieve watchlist.");
        }
    }

    /**
     * POST /api/watchlist
     * Idempotently saves a listing to the authenticated user's watchlist.
     */
    @PostMapping
    public ResponseEntity<Map<String, Object>> addToWatchlist(HttpServletRequest request) {
        AuthenticatedUser actor = jwtService.extractAuthenticatedUser(request);
        if (actor == null) {
            return errorResponse(HttpStatus.UNAUTHORIZED, "Authentication required. Please sign in to save listings.");
        }

        Map<String, Object> body;
        try {
            body = readJsonBody(request);
        } catch (IOException ex) {
            return errorResponse(HttpStatus.BAD_REQUEST, "Invalid JSON request body.");
        }
        if (body == null) {
            return errorResponse(HttpStatus.BAD_REQUEST, "listingId is required.");
        }

        Long listingId = toLong(firstValue(body, "listingId", "listing_id"));
        if (listingId == null || listingId <= 0L) {
            return errorResponse(HttpStatus.BAD_REQUEST, "A valid listingId is required.");
        }

        try (Connection conn = DatabasePool.getInstance().getConnection()) {
            try (PreparedStatement checkPs = conn.prepareStatement(
                    "SELECT listing_status FROM product_listings WHERE listing_id = ? LIMIT 1")) {
                checkPs.setLong(1, listingId);
                try (ResultSet rs = checkPs.executeQuery()) {
                    if (!rs.next() || "HIDDEN".equalsIgnoreCase(rs.getString("listing_status"))) {
                        return errorResponse(HttpStatus.NOT_FOUND, "Listing not found.");
                    }
                }
            }

            try (PreparedStatement ps = conn.prepareStatement(
                    "INSERT IGNORE INTO watchlist_items (user_id, listing_id, added_at) VALUES (?, ?, NOW())")) {
                ps.setLong(1, actor.getUserId());
                ps.setLong(2, listingId);
                ps.executeUpdate();
            }

            Map<String, Object> resp = new LinkedHashMap<>();
            resp.put("success", true);
            resp.put("listing_id", listingId);
            resp.put("listingId", listingId);
            resp.put("message", "Added to watchlist.");
            return ResponseEntity.status(HttpStatus.CREATED).body(resp);
        } catch (Exception ex) {
            return errorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to update watchlist.");
        }
    }

    /**
     * DELETE /api/watchlist/{listingId}
     */
    @DeleteMapping("/{listingId}")
    public ResponseEntity<Map<String, Object>> removeFromWatchlistByPath(
            @PathVariable("listingId") long listingId,
            HttpServletRequest request
    ) {
        return removeFromWatchlistInternal(listingId, request);
    }

    /**
     * DELETE /api/watchlist?listingId=...
     */
    @DeleteMapping
    public ResponseEntity<Map<String, Object>> removeFromWatchlistByQuery(
            @RequestParam(name = "listingId", required = false) Long listingIdCamel,
            @RequestParam(name = "listing_id", required = false) Long listingIdSnake,
            HttpServletRequest request
    ) {
        Long listingId = listingIdCamel != null ? listingIdCamel : listingIdSnake;
        if (listingId == null || listingId <= 0L) {
            return errorResponse(HttpStatus.BAD_REQUEST, "A valid listingId is required.");
        }
        return removeFromWatchlistInternal(listingId, request);
    }

    private ResponseEntity<Map<String, Object>> removeFromWatchlistInternal(
            long listingId,
            HttpServletRequest request
    ) {
        AuthenticatedUser actor = jwtService.extractAuthenticatedUser(request);
        if (actor == null) {
            return errorResponse(HttpStatus.UNAUTHORIZED, "Authentication required.");
        }

        try (Connection conn = DatabasePool.getInstance().getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "DELETE FROM watchlist_items WHERE user_id = ? AND listing_id = ?")) {
            ps.setLong(1, actor.getUserId());
            ps.setLong(2, listingId);
            ps.executeUpdate();

            Map<String, Object> resp = new LinkedHashMap<>();
            resp.put("success", true);
            resp.put("listing_id", listingId);
            resp.put("listingId", listingId);
            resp.put("message", "Removed from watchlist.");
            return ResponseEntity.ok(resp);
        } catch (Exception ex) {
            return errorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to remove item from watchlist.");
        }
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, Object>> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        return errorResponse(HttpStatus.BAD_REQUEST, "Invalid listing identifier.");
    }

    private static ListingDto mapListingRow(ResultSet rs) throws SQLException {
        ListingDto dto = new ListingDto();
        dto.setListingId(rs.getLong("listing_id"));
        dto.setSellerId(rs.getLong("seller_id"));
        dto.setTitle(rs.getString("title"));
        dto.setDescription(rs.getString("description"));
        dto.setCategory(rs.getString("category"));
        dto.setOriginalPrice(getNullableDouble(rs, "original_price"));
        dto.setAgeInMonths(rs.getInt("age_in_months"));
        dto.setItemCondition(rs.getString("item_condition"));
        dto.setSuggestedMinPrice(getNullableDouble(rs, "suggested_min_price"));
        dto.setSuggestedMaxPrice(getNullableDouble(rs, "suggested_max_price"));
        dto.setCurrentAskingPrice(getNullableDouble(rs, "current_asking_price"));
        dto.setPickupLocation(rs.getString("pickup_location"));
        dto.setListingStatus(rs.getString("listing_status"));
        dto.setIsNegotiable(rs.getInt("is_negotiable") == 1);
        dto.setAutoDropEnabled(rs.getInt("auto_drop_enabled") == 1);

        Timestamp publishedAt = rs.getTimestamp("published_at");
        dto.setPublishedAt(publishedAt != null ? publishedAt.toInstant().toString() : null);
        Timestamp updatedAt = rs.getTimestamp("updated_at");
        dto.setUpdatedAt(updatedAt != null ? updatedAt.toInstant().toString() : null);

        dto.setSellerName(rs.getString("seller_name"));
        dto.setSellerRating(getNullableDouble(rs, "seller_rating"));
        dto.setSellerReviews(rs.getInt("seller_reviews"));
        dto.setCampusArea(rs.getString("seller_campus_area"));
        dto.setIsCampusVerified(rs.getInt("is_campus_verified") == 1);

        String imageUrl = rs.getString("image_url");
        dto.setImageUrl(imageUrl);
        if (imageUrl != null && !imageUrl.isBlank()) {
            dto.setImages(List.of(imageUrl));
        }

        dto.setMinReservePrice(getNullableDouble(rs, "min_reserve_price"));
        dto.setDropPercentage(getNullableDouble(rs, "drop_percentage"));

        Timestamp nextDropAt = rs.getTimestamp("next_drop_at");
        dto.setNextDropAt(nextDropAt != null ? nextDropAt.toInstant().toString() : null);

        Object isHaltedObj = rs.getObject("is_halted");
        if (isHaltedObj instanceof Number num) {
            dto.setIsHalted(num.intValue() == 1);
        } else if (isHaltedObj instanceof Boolean boolVal) {
            dto.setIsHalted(boolVal);
        } else {
            dto.setIsHalted(false);
        }
        return dto;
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

    private static Double getNullableDouble(ResultSet rs, String column) throws SQLException {
        Object obj = rs.getObject(column);
        if (obj == null) {
            return null;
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
