package ru.dfs.coordinator.node;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record HeartbeatRequest(
        @NotBlank(message = "Укажите адрес узла") String address,
        @Min(value = 0, message = "Ёмкость не может быть отрицательной") long capacityBytes,
        @Min(value = 0, message = "Занятое место не может быть отрицательным") long usedBytes) {
}
