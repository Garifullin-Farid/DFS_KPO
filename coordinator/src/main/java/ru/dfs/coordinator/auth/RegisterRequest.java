package ru.dfs.coordinator.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "Укажите адрес почты")
        @Email(message = "Некорректный адрес почты")
        @Size(max = 255, message = "Адрес почты слишком длинный")
        String email,

        @NotBlank(message = "Укажите пароль")
        @Size(min = 8, max = 72, message = "Пароль должен содержать от 8 до 72 символов")
        String password) {
}
