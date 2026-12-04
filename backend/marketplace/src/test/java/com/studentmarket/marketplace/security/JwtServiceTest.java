package com.studentmarket.marketplace.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class JwtServiceTest {

    // HS256 needs a key of at least 32 bytes
    private static final String SECRET = "test-secret-key-that-is-at-least-32-bytes-long!!";

    private JwtService jwtService;

    @BeforeEach
    void setUp() {
        jwtService = new JwtService(SECRET, 3_600_000L); // 1 hour
    }

    @Test
    void generateToken_producesValidToken() {
        String token = jwtService.generateToken(1L, "student@uni.edu");

        assertNotNull(token);
        assertTrue(jwtService.isValid(token));
    }

    @Test
    void extractEmail_returnsSubject() {
        String token = jwtService.generateToken(1L, "student@uni.edu");

        assertEquals("student@uni.edu", jwtService.extractEmail(token));
    }

    @Test
    void isValid_expiredToken_returnsFalse() {
        JwtService shortLived = new JwtService(SECRET, -1000L); // already expired
        String token = shortLived.generateToken(1L, "student@uni.edu");

        assertFalse(jwtService.isValid(token));
    }

    @Test
    void isValid_tokenSignedWithOtherKey_returnsFalse() {
        JwtService other = new JwtService("a-completely-different-secret-key-32-bytes-min!!", 3_600_000L);
        String token = other.generateToken(1L, "student@uni.edu");

        assertFalse(jwtService.isValid(token));
    }

    @Test
    void isValid_garbageToken_returnsFalse() {
        assertFalse(jwtService.isValid("not.a.jwt"));
    }

    @Test
    void isValid_emptyToken_returnsFalse() {
        assertFalse(jwtService.isValid(""));
    }
}
