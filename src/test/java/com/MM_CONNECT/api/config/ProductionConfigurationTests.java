package com.MM_CONNECT.api.config;

import com.MM_CONNECT.api.auth.JwtAuthFilter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.cors.CorsConfiguration;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class ProductionConfigurationTests {
    private MockEnvironment production() {
        var environment = new MockEnvironment();
        environment.setActiveProfiles("prod");
        return environment;
    }

    private CorsConfiguration cors(String origins, MockEnvironment environment) {
        return new SecurityRuleConfig(mock(JwtAuthFilter.class))
                .corsConfigurationSource(origins, environment)
                .getCorsConfiguration(new MockHttpServletRequest("GET", "/v1/config"));
    }

    @Test void productionAllowsOnlyExplicitOrigins() {
        var config = cors("https://member.example.test, https://admin.example.test", production());
        assertEquals("https://member.example.test", config.checkOrigin("https://member.example.test"));
        assertEquals("https://admin.example.test", config.checkOrigin("https://admin.example.test"));
        assertNull(config.checkOrigin("https://member.example.test.evil.test"));
        assertNull(config.checkOrigin("https://unlisted.example.test"));
    }

    @Test void emptyProductionOriginsDenyCrossOriginBrowserAccess() {
        assertNull(cors("", production()).checkOrigin("https://unlisted.example.test"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"*", "https://*.example.test", "https://example.test/path",
            "https://example.test/", "https://user@example.test", "https://example.test?x=y",
            "file:///tmp/page", "example.test"})
    void productionRejectsUnsafeOrMalformedOrigins(String origin) {
        assertThrows(RuntimeException.class, () -> cors(origin, production()));
    }

    @Test void localWildcardBehaviourIsPreserved() {
        assertEquals("https://local.example.test",
                cors("*", new MockEnvironment()).checkOrigin("https://local.example.test"));
    }

    @Test void productionRequiresStrongSecretAndExternalFirebaseFile() {
        var environment = production()
                .withProperty("security.jwt.secret-key", "x".repeat(64))
                .withProperty("firebase.credentials-location", "file:/run/secrets/firebase-admin.json");
        assertDoesNotThrow(() -> new ProductionSettingsConfig(environment));
        environment.setProperty("security.jwt.secret-key", "short");
        assertThrows(IllegalStateException.class, () -> new ProductionSettingsConfig(environment));
        environment.setProperty("security.jwt.secret-key", "x".repeat(64));
        environment.setProperty("firebase.credentials-location", "classpath:firebase-admin.json");
        assertThrows(IllegalStateException.class, () -> new ProductionSettingsConfig(environment));
    }
}
