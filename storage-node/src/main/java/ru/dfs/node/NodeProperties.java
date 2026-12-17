package ru.dfs.node;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "node")
public record NodeProperties(String dataDir, String secret, long capacityBytes, String address,
                             String coordinatorUrl) {
}
