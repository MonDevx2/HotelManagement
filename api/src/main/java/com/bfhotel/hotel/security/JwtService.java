package com.bfhotel.hotel.security;

import com.bfhotel.hotel.domain.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import tools.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class JwtService {
    private static final Base64.Encoder B64_ENC = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder B64_DEC = Base64.getUrlDecoder();
    private final ObjectMapper objectMapper = new ObjectMapper();
    private static final int MIN_SECRET_BYTES = 32;
    private static final Logger log = LoggerFactory.getLogger(JwtService.class);
    private final byte[] secret;
    private final long expirationMs;

    public JwtService(
            @Value("${app.jwt.secret}") String secret,
            @Value("${app.jwt.expiration-ms}") long expirationMs,
            @Value("${app.jwt.allow-generated-secret:false}") boolean allowGeneratedSecret) {
        this.secret = resolveSecret(secret, allowGeneratedSecret);
        this.expirationMs = expirationMs;
    }

    private static byte[] resolveSecret(String configured, boolean allowGenerated) {
        if (configured == null || configured.isBlank()) {
            if (!allowGenerated) {
                throw new IllegalStateException("JWT_SECRET is required. Generate one with: openssl rand -base64 48");
            }
            log.warn("JWT_SECRET is not set. Using a random key, so every login ends when the API restarts.");
            byte[] generated = new byte[48];
            new SecureRandom().nextBytes(generated);
            return generated;
        }
        // Sample values that used to ship in this repository are public, so never accept them.
        if (configured.contains("change-me") || configured.contains("change-this")) {
            throw new IllegalStateException("JWT_SECRET is still a sample value. Generate one with: openssl rand -base64 48");
        }
        byte[] bytes = configured.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("JWT_SECRET must be at least " + MIN_SECRET_BYTES + " bytes long");
        }
        return bytes;
    }

    public String generateToken(User user) {
        try {
            Map<String, Object> header = Map.of("alg", "HS256", "typ", "JWT");
            long nowSec = Instant.now().getEpochSecond();
            long expSec = nowSec + (expirationMs / 1000);
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("sub", user.getUsername());
            payload.put("uid", user.getId());
            payload.put("role", user.getRole().getCode());
            payload.put("name", user.getFullName());
            payload.put("ver", user.getTokenVersion());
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
