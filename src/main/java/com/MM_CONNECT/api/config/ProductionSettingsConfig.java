package com.MM_CONNECT.api.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;

/** Reject unsafe production defaults before considering startup successful. */
@Configuration
@Profile("prod")
public class ProductionSettingsConfig {
    public ProductionSettingsConfig(Environment environment) {
        String signingSecret = environment.getRequiredProperty("security.jwt.secret-key");
        if (signingSecret.isBlank() || signingSecret.length() < 32) {
            throw new IllegalStateException("Production JWT signing secret must contain at least 32 characters");
        }
        String firebaseLocation = environment.getRequiredProperty("firebase.credentials-location");
        if (!firebaseLocation.startsWith("file:")) {
            throw new IllegalStateException("Production Firebase credentials must be an external file resource");
        }
    }
}
