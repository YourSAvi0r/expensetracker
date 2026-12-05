package com.expensetracker.controller;

import com.expensetracker.dto.AppHealthResponse;
import com.expensetracker.dto.DatabaseHealthResponse;
import com.expensetracker.service.DatabaseHealthService;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Health-check endpoints. Controllers only handle HTTP; the work is done in the service. */
@RestController
@RequestMapping("/api/health")
public class HealthController {

    private final DatabaseHealthService databaseHealthService;
    private final String applicationName;

    public HealthController(DatabaseHealthService databaseHealthService,
                            @Value("${spring.application.name}") String applicationName) {
        this.databaseHealthService = databaseHealthService;
        this.applicationName = applicationName;
    }

    /** GET /api/health - is the Spring Boot application itself running? (does not touch MySQL) */
    @GetMapping
    public AppHealthResponse health() {
        return new AppHealthResponse("UP", applicationName, Instant.now());
    }

    /** GET /api/health/db - can the application reach MySQL, and does the schema exist? (read-only) */
    @GetMapping("/db")
    public ResponseEntity<DatabaseHealthResponse> databaseHealth() {
        DatabaseHealthResponse result = databaseHealthService.check();
        HttpStatus status = "DOWN".equals(result.status()) ? HttpStatus.SERVICE_UNAVAILABLE : HttpStatus.OK;
        return ResponseEntity.status(status).body(result);
    }
}
