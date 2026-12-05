package ru.dfs.coordinator.file;

import java.time.Instant;

public record FileResponse(Long id, String name, long sizeBytes, Instant createdAt) {
}
