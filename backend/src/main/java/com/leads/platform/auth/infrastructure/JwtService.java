package com.leads.platform.auth.infrastructure;

import com.leads.platform.common.JsonHelper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class JwtService {
    private static final String HEADER_B64 = Base64.getUrlEncoder().withoutPadding()
            .encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));

    private final byte[] secretBytes;
    private final long expirationMs;
    private final JsonHelper json;

    public JwtService(
            @Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.expiration-ms}") long expirationMs,
            JsonHelper json) {
        this.secretBytes = secret.getBytes(StandardCharsets.UTF_8);
        this.expirationMs = expirationMs;
        this.json = json;
    }

    public String generateToken(String userId, String username, List<String> roles) {
        long nowSec = System.currentTimeMillis() / 1000L;
        long expSec = nowSec + (expirationMs / 1000L);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sub", username);
        payload.put("uid", userId);
        payload.put("roles", roles);
        payload.put("iat", nowSec);
        payload.put("exp", expSec);

        String payloadB64 = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(json.toJson(payload).getBytes(StandardCharsets.UTF_8));
        String signingInput = HEADER_B64 + "." + payloadB64;
        String sigB64 = sign(signingInput);
        return signingInput + "." + sigB64;
    }

    public Map<String, Object> parseAndValidate(String token) {
        if (token == null || token.isBlank()) return null;
        String[] parts = token.split("\\.");
        if (parts.length != 3) return null;

        String signingInput = parts[0] + "." + parts[1];
        String expectedSig = sign(signingInput);
        if (!MessageDigest.isEqual(
                expectedSig.getBytes(StandardCharsets.UTF_8),
                parts[2].getBytes(StandardCharsets.UTF_8))) {
            return null;
        }

        try {
            String payloadJson = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
            Map<String, Object> claims = json.toMap(payloadJson);
            Object expObj = claims.get("exp");
            if (expObj instanceof Number expNum) {
                if (System.currentTimeMillis() / 1000L > expNum.longValue()) {
                    return null;
                }
            } else {
                return null;
            }
            return claims;
        } catch (Exception e) {
            return null;
        }
    }

    private String sign(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secretBytes, "HmacSHA256"));
            byte[] raw = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        } catch (Exception e) {
            throw new IllegalStateException("JWT signing failed", e);
        }
    }
}
