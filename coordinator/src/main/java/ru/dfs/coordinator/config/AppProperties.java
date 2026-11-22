package ru.dfs.coordinator.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(Jwt jwt, long defaultQuotaBytes) {

    public record Jwt(String secret, long ttlMinutes) {
    }
}
