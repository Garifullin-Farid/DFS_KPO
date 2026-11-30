package ru.dfs.coordinator.profile;

import java.time.Instant;

public record ProfileResponse(
        Long id,
        String email,
        long quotaBytes,
        long usedBytes,
        long freeBytes,
        Instant createdAt) {
}
