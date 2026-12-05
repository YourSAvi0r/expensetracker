package com.expensetracker.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;

public record MarkNotificationsReadRequest(
        @Size(max = 50) List<@NotBlank @Size(max = 500) String> readAlerts) {
}
