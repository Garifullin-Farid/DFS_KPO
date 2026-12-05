package ru.dfs.coordinator.file;

public record ChunkInfo(int index, Long chunkId, long sizeBytes, String sha256, String node) {
}
