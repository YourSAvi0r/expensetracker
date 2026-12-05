package com.expensetracker.controller;

import com.expensetracker.dto.CsvImportResponse;
import com.expensetracker.security.AuthenticatedUser;
import com.expensetracker.service.CsvService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/transactions")
public class CsvController {

    private final CsvService csvService;

    public CsvController(CsvService csvService) {
        this.csvService = csvService;
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> export(@AuthenticationPrincipal AuthenticatedUser me) {
        byte[] csv = csvService.exportTransactions(me.userId())
                .getBytes(java.nio.charset.StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename("transactions.csv")
                                .build()
                                .toString())
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(csv);
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public CsvImportResponse importFile(@AuthenticationPrincipal AuthenticatedUser me,
                                        @RequestParam("file") MultipartFile file) {
        return csvService.importTransactions(me.userId(), file);
    }

    @PostMapping(value = "/import", consumes = "text/csv")
    public CsvImportResponse importText(@AuthenticationPrincipal AuthenticatedUser me,
                                        @RequestBody String csv) {
        return csvService.importTransactions(me.userId(), csv);
    }
}
