package com.grandaurora.hotel.security;

import tools.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class JwtService {
    private static final Base64.Encoder B64_ENC = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder B64_DEC = Base64.getUrlDecoder();
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final byte[] secret;
    private final long expirationMs;

    public JwtService(
            @Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.expiration-ms}") long expirationMs) {
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
        this.expirationMs = expirationMs;
    }

    public String generateToken(Long userId, String username, String roleCode, String fullName) {
        try {
            Map<String, Object> header = Map.of("alg", "HS256", "typ", "JWT");
            long nowSec = Instant.now().getEpochSecond();
            long expSec = nowSec + (expirationMs / 1000);
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("sub", username);
            payload.put("uid", userId);
            payload.put("role", roleCode);
            payload.put("name", fullName);
            payload.put("iat", nowSec);
            payload.put("exp", expSec);

            String headerB64 = B64_ENC.encodeToString(objectMapper.writeValueAsBytes(header));
            String payloadB64 = B64_ENC.encodeToString(objectMapper.writeValueAsBytes(payload));
            String signingInput = headerB64 + "." + payloadB64;
            String signature = sign(signingInput);
            return signingInput + "." + signature;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to generate JWT", e);
        }
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> parseAndValidate(String token) {
        try {
            String[] parts = token.split("\\.");
            if (parts.length != 3) return null;
            String signingInput = parts[0] + "." + parts[1];
            String expected = sign(signingInput);
            if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                    parts[2].getBytes(StandardCharsets.UTF_8))) {
                return null;
            }
            Map<String, Object> claims = objectMapper.readValue(B64_DEC.decode(parts[1]), Map.class);
            Number exp = (Number) claims.get("exp");
            if (exp == null || Instant.now().getEpochSecond() >= exp.longValue()) {
                return null;
            }
            return claims;
        } catch (Exception e) {
            return null;
        }
    }

    private String sign(String input) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret, "HmacSHA256"));
        return B64_ENC.encodeToString(mac.doFinal(input.getBytes(StandardCharsets.UTF_8)));
    }
}
