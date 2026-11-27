package ru.dfs.coordinator.auth;

import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
        @NotBlank(message = "Укажите адрес почты") String email,
        @NotBlank(message = "Укажите пароль") String password) {
}
