package ru.dfs.coordinator.file;

import java.util.List;

public record ChunkInfo(int index, Long chunkId, long sizeBytes, String sha256, List<String> nodes, int copies) {
}
