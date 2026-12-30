package io.github.abdelhakjaafari.transfer.common;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app")
public record AppProperties(String jwtSecret, Duration tokenLifetime, String adminEmail, String adminPassword,
        Duration outboxDelay) {

    public AppProperties {
        if (jwtSecret == null || jwtSecret.length() < 32) {
            throw new IllegalArgumentException("JWT_SECRET must have at least 32 characters");
        }
    }
}
