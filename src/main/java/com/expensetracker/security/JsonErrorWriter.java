package com.expensetracker.security;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;

/**
 * Security filters run BEFORE Spring MVC, so GlobalExceptionHandler cannot answer for them.
 * This writes the same JSON shape as ApiError by hand. Messages are fixed texts written by us.
 */
final class JsonErrorWriter {

    private JsonErrorWriter() {
    }

    static void write(HttpServletResponse response, int status, String error, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        String body = "{\"timestamp\":\"" + Instant.now() + "\","
                + "\"status\":" + status + ","
                + "\"error\":\"" + error + "\","
                + "\"message\":\"" + message.replace("\\", "\\\\").replace("\"", "\\\"") + "\","
                + "\"fieldErrors\":{}}";
        response.getWriter().write(body);
    }
}
