package ru.dfs.coordinator.file;

import java.time.Instant;
import java.util.List;

public record FileDetailsResponse(Long id, String name, long sizeBytes, String sha256, Instant createdAt,
                                  String replication, List<ChunkInfo> chunks) {
}
