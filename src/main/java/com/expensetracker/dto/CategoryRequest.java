package com.expensetracker.dto;

import com.expensetracker.entity.enums.EntryType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CategoryRequest(
        @NotBlank(message = "Enter a category name.")
        @Size(max = 50, message = "Category name must be 50 characters or fewer.")
        String categoryName,
        @NotNull(message = "Choose Income or Expense.")
        EntryType type,
        @Pattern(regexp = "^#[0-9A-Fa-f]{6}$", message = "Colour must use the format #RRGGBB.")
        String color) {
}
