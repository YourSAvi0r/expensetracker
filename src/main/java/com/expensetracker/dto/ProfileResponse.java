package com.expensetracker.dto;

import com.expensetracker.entity.enums.MenuStyle;
import com.expensetracker.entity.enums.ThemeMode;
import java.math.BigDecimal;
import java.util.List;

public record ProfileResponse(
        String fullName,
        String username,
        String email,
        BigDecimal minBalance,
        ThemeMode theme,
        MenuStyle menuStyle,
        boolean menuShowDesc,
        List<String> menuHidden,
        List<String> menuOrder,
        boolean hasProfilePhoto) {
}
