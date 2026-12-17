package ru.dfs.coordinator.node;

import java.time.Instant;

public record NodeResponse(Long id, String address, NodeStatus status, long capacityBytes, long usedBytes,
                           long chunkCount, Instant lastHeartbeat) {
}
