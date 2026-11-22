package ru.dfs.coordinator.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "storage")
public record StorageProperties(String nodes, String nodeSecret, long nodeCapacityBytes, int chunkSizeBytes) {
}
