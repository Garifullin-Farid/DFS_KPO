package ru.dfs.coordinator.auth;

public record AuthResponse(String token, long expiresInSeconds, String email) {
}
