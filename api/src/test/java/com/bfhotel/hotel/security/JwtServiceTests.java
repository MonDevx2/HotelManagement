package com.bfhotel.hotel.security;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class JwtServiceTests {
    @ParameterizedTest
    @ValueSource(strings = {"", "short",
            "bfhotel-secret-key-change-me-in-production-2026-secure",
            "change-this-secret-in-production-to-a-long-random-key-2026"})
    void productionRefusesMissingWeakAndSampleSecrets(String secret) {
        assertThrows(IllegalStateException.class, () -> new JwtService(secret, 1000, false));
    }

    @Test
    void developmentRunsWithoutASecret() {
        assertDoesNotThrow(() -> new JwtService("", 1000, true));
    }
}
