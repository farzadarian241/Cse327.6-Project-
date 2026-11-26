package com.haatbodol.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseCookie;
import org.springframework.mock.web.MockHttpServletRequest;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SecurityServicesTest {

    private static final String TEST_SECRET = "haatbodol_unit_test_jwt_secret_key_2026_secure";

    @Test
    void passwordServiceHashesAndVerifiesWithBcrypt() {
        PasswordService passwordService = new PasswordService();

        String hash1 = passwordService.hashPassword("CampusPass123!");
        String hash2 = passwordService.hashPassword("CampusPass123!");

        assertNotNull(hash1);
        assertTrue(hash1.startsWith("$2"));
        assertNotEquals(hash1, hash2);

        assertTrue(passwordService.verifyPassword("CampusPass123!", hash1));
        assertTrue(passwordService.matches("CampusPass123!", hash2));
        assertFalse(passwordService.verifyPassword("WrongPassword", hash1));
        assertFalse(passwordService.verifyPassword(null, hash1));
        assertFalse(passwordService.verifyPassword("CampusPass123!", null));
        assertFalse(passwordService.verifyPassword("CampusPass123!", "not-a-valid-bcrypt-hash"));

        assertThrows(IllegalArgumentException.class, () -> passwordService.hashPassword(null));
    }

    @Test
    void jwtServiceSignsValidatesAndRejectsTamperedOrExpiredTokens() {
        JwtService jwtService = new JwtService(TEST_SECRET, false);

        Map<String, Object> claims = Map.of(
                "user_id", 42L,
                "email", "student@buet.ac.bd",
                "active_role", "SELLER",
                "account_type", "USER"
        );

        String token = jwtService.signAuthToken(claims);
        assertNotNull(token);

        Map<String, Object> decoded = jwtService.verifyAuthToken(token);
        assertNotNull(decoded);
        assertEquals(42L, decoded.get("user_id"));
        assertEquals("student@buet.ac.bd", decoded.get("email"));
        assertEquals("SELLER", decoded.get("active_role"));
        assertEquals("USER", decoded.get("account_type"));

        // Tampered signature / payload is rejected
        String tampered = token.substring(0, token.length() - 4) + "abcd";
        assertNull(jwtService.verifyAuthToken(tampered));

        // Token signed with another secret is rejected
        JwtService otherSecretService = new JwtService("completely_different_jwt_secret_key_for_test", false);
        assertNull(otherSecretService.verifyAuthToken(token));

        // Expired token is rejected
        SecretKey key = Keys.hmacShaKeyFor(TEST_SECRET.getBytes(StandardCharsets.UTF_8));
        String expiredToken = Jwts.builder()
                .subject("42")
                .claim("user_id", 42L)
                .claim("email", "student@buet.ac.bd")
                .issuedAt(Date.from(Instant.now().minusSeconds(7200)))
                .expiration(Date.from(Instant.now().minusSeconds(60)))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
        assertNull(jwtService.verifyAuthToken(expiredToken));

        assertNull(jwtService.verifyAuthToken(null));
        assertNull(jwtService.verifyAuthToken("   "));
        assertNull(jwtService.verifyAuthToken("malformed.jwt"));
    }

    @Test
    void jwtServiceDetectsCampusEmailsSanitizesUsersAndExtractsCookies() {
        JwtService jwtService = new JwtService(TEST_SECRET, false);

        // .edu, .edu.bd, and .ac.bd domains
        assertTrue(jwtService.isCampusEmail("alice@mit.edu"));
        assertTrue(jwtService.isCampusEmail("BOB@BRACU.EDU.BD"));
        assertTrue(jwtService.isCampusEmail("  carol@cse.buet.ac.bd "));
        assertTrue(jwtService.isCampusEmail("dave@du.ac.bd"));

        // Non-campus domains
        assertFalse(jwtService.isCampusEmail("user@gmail.com"));
        assertFalse(jwtService.isCampusEmail("user@yahoo.com"));
        assertFalse(jwtService.isCampusEmail("user@myedu.com"));
        assertFalse(jwtService.isCampusEmail("user@campus.edu.org"));
        assertFalse(jwtService.isCampusEmail(""));
        assertFalse(jwtService.isCampusEmail(null));

        // User sanitization strips password_hash and normalizes is_campus_verified
        Map<String, Object> rawUser = new LinkedHashMap<>();
        rawUser.put("user_id", 10L);
        rawUser.put("email", "carol@cse.buet.ac.bd");
        rawUser.put("password_hash", "$2a$10$secret");
        rawUser.put("is_campus_verified", true);

        Map<String, Object> sanitized = jwtService.sanitizeUser(rawUser);
        assertFalse(sanitized.containsKey("password_hash"));
        assertEquals(1, sanitized.get("is_campus_verified"));
        assertTrue(rawUser.containsKey("password_hash"));

        // Cookie creation and extraction
        String token = jwtService.signAuthToken(Map.of(
                "user_id", 10L,
                "email", "carol@cse.buet.ac.bd",
                "active_role", "BUYER",
                "account_type", "ADMIN"
        ));
        ResponseCookie authCookie = jwtService.createAuthCookie(token);
        assertEquals(JwtService.SESSION_COOKIE_NAME, authCookie.getName());
        assertTrue(authCookie.isHttpOnly());

        ResponseCookie clearCookie = jwtService.createClearCookie();
        assertEquals(0L, clearCookie.getMaxAge().getSeconds());

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Cookie", JwtService.SESSION_COOKIE_NAME + "=" + token);
        AuthenticatedUser principal = jwtService.extractAuthenticatedUser(request);
        assertNotNull(principal);
        assertEquals(10L, principal.getUserId());
        assertTrue(principal.isAdmin());
    }
}
