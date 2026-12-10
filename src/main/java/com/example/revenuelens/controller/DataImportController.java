
package com.example.revenuelens.controller;

import com.example.revenuelens.entity.DataImport;
import com.example.revenuelens.dto.ImportResultDTO;

import com.example.revenuelens.service.DataImportService;
import com.example.revenuelens.service.SalesImportService;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/imports")
public class DataImportController {

    private final DataImportService dataImportService;
    private final SalesImportService salesImportService;

    public DataImportController(
            DataImportService dataImportService,
            SalesImportService salesImportService) {

        this.dataImportService = dataImportService;
        this.salesImportService = salesImportService;
    }

    // Create an import record
    @PostMapping
    public DataImport createImport(
            @RequestParam String fileName,
            @RequestParam Long businessId,
            Authentication authentication) {

        String email = authentication.getName();

        return dataImportService.createImport(
                fileName, businessId, email);
    }

    // Upload and process CSV or Excel files (Sales, Products, Customers)
    @PostMapping("/upload")
    public ImportResultDTO uploadSalesFile(
            @RequestParam("file") MultipartFile file,
            @RequestParam Long businessId,
            @RequestParam(defaultValue = "Sales") String importType,
            Authentication authentication) {

        String email = authentication.getName();

        return salesImportService.importFile(
                file, businessId, importType, email);
    }

    // Delete an import record belonging to the authenticated user
    @DeleteMapping("/{id}")
    public java.util.Map<String, Object> deleteImport(
            @PathVariable Long id,
            Authentication authentication) {

        dataImportService.deleteImport(id, authentication.getName());
        return java.util.Map.of("deleted", true, "id", id);
    }

    // Get import history for a business
    @GetMapping("/business/{businessId}")
    public List<DataImport> getImportsByBusiness(
            @PathVariable Long businessId,
            Authentication authentication) {

        String email = authentication.getName();

        return dataImportService.getImportsByBusiness(
                businessId, email);
    }

    // Get an individual import record
    @GetMapping("/{id}")
    public DataImport getImportById(
            @PathVariable Long id,
            Authentication authentication) {

        String email = authentication.getName();

        return dataImportService.getImportById(id, email);
    }

    // Update import processing details
    @PutMapping("/{id}/status")
    public DataImport updateImportStatus(
            @PathVariable Long id,
            @RequestParam String status,
            @RequestParam Integer totalRows,
            @RequestParam Integer successfulRows,
            @RequestParam Integer failedRows,
            @RequestParam(required = false) String errorDetails,
            Authentication authentication) {

        String email = authentication.getName();

        return dataImportService.updateImportStatus(
                id,
                status,
                totalRows,
                successfulRows,
                failedRows,
                errorDetails,
                email
        );
    }
}
