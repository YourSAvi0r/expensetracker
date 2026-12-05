package com.expensetracker.controller;

import com.expensetracker.dto.MappingCheckResponse;
import com.expensetracker.service.MappingCheckService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Development-only diagnostics. Returns 404 when app.diagnostics.enabled=false. */
@RestController
@RequestMapping("/api/diagnostics")
public class DiagnosticsController {

    private final MappingCheckService mappingCheckService;
    private final boolean enabled;

    public DiagnosticsController(MappingCheckService mappingCheckService,
                                 @Value("${app.diagnostics.enabled:false}") boolean enabled) {
        this.mappingCheckService = mappingCheckService;
        this.enabled = enabled;
    }

    /** GET /api/diagnostics/mappings - read-only check that every entity maps to real data. */
    @GetMapping("/mappings")
    public ResponseEntity<MappingCheckResponse> mappings() {
        if (!enabled) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
        return ResponseEntity.ok(mappingCheckService.check());
    }
}
