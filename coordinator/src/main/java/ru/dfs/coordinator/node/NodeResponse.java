package ru.dfs.coordinator.node;

public record NodeResponse(Long id, String address, NodeStatus status, long capacityBytes, long chunkCount) {
}
