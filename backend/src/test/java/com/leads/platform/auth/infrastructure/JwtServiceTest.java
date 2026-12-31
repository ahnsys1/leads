package com.leads.platform.auth.infrastructure;

import com.leads.platform.common.JsonHelper;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class JwtServiceTest {
    private static final String SECRET = "test-secret-key-with-sufficient-length-123456";
    private final JsonHelper json = new JsonHelper(new ObjectMapper());

    @Test
    void generatesAndValidatesTokenWithClaims() {
        JwtService service = new JwtService(SECRET, 60_000L, json);
        String token = service.generateToken("user-123", "jan", List.of("ADMIN", "USER"));

        Map<String, Object> claims = service.parseAndValidate(token);
        assertNotNull(claims);
        assertEquals("jan", claims.get("sub"));
        assertEquals("user-123", claims.get("uid"));
        assertEquals(List.of("ADMIN", "USER"), claims.get("roles"));
    }

    @Test
    void rejectsTamperedToken() {
        JwtService service = new JwtService(SECRET, 60_000L, json);
        String token = service.generateToken("user-123", "jan", List.of("USER"));
        String tampered = token.substring(0, token.length() - 2) + "xx";

        assertNull(service.parseAndValidate(tampered));
    }

    @Test
    void rejectsExpiredToken() {
        JwtService service = new JwtService(SECRET, -5_000L, json);
        String token = service.generateToken("user-123", "jan", List.of("USER"));

        assertNull(service.parseAndValidate(token));
    }

    @Test
    void rejectsMalformedToken() {
        JwtService service = new JwtService(SECRET, 60_000L, json);
        assertNull(service.parseAndValidate("not-a-jwt"));
        assertNull(service.parseAndValidate(""));
        assertNull(service.parseAndValidate(null));
    }
}
