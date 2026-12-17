package ru.dfs.coordinator.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "cluster")
public record ClusterProperties(int replicationFactor, long offlineAfterSeconds) {
}
