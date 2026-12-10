
package com.example.revenuelens.service;

import com.example.revenuelens.entity.Business;
import com.example.revenuelens.entity.DataImport;

import com.example.revenuelens.repository.BusinessRepository;
import com.example.revenuelens.repository.DataImportRepository;

import com.example.revenuelens.exception.ResourceNotFoundException;

import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class DataImportService {

    private final DataImportRepository dataImportRepository;
    private final BusinessRepository businessRepository;

    public DataImportService(
            DataImportRepository dataImportRepository,
            BusinessRepository businessRepository) {

        this.dataImportRepository = dataImportRepository;
        this.businessRepository = businessRepository;
    }

    // Create a new import record
    public DataImport createImport(
            String fileName,
            Long businessId,
            String email) {

        Business business = businessRepository
                .findByIdAndOwnerEmail(businessId, email)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Business not found"));

        DataImport dataImport = new DataImport();

        dataImport.setFileName(fileName);
        dataImport.setBusiness(business);
        dataImport.setStatus("PENDING");

        return dataImportRepository.save(dataImport);
    }

    // Get import history for an authorized business
    public List<DataImport> getImportsByBusiness(
            Long businessId,
            String email) {

        businessRepository
                .findByIdAndOwnerEmail(businessId, email)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Business not found"));

        return dataImportRepository.findByBusinessIdOrderByImportedAtDesc(businessId);
    }

    // Get a specific import belonging to the authenticated user
    public DataImport getImportById(
            Long id,
            String email) {

        return dataImportRepository
                .findByIdAndBusinessOwnerEmail(id, email)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Import record not found"));
    }

    // Delete an import record belonging to the authenticated user
    public void deleteImport(Long id, String email) {
        DataImport dataImport = getImportById(id, email);
        dataImportRepository.delete(dataImport);
    }

    // Update import processing details
    public DataImport updateImportStatus(
            Long id,
            String status,
            Integer totalRows,
            Integer successfulRows,
            Integer failedRows,
            String errorDetails,
            String email) {

        DataImport dataImport = getImportById(id, email);

        dataImport.setStatus(status);
        dataImport.setTotalRows(totalRows);
        dataImport.setSuccessfulRows(successfulRows);
        dataImport.setFailedRows(failedRows);
        dataImport.setErrorDetails(errorDetails);

        return dataImportRepository.save(dataImport);
    }
}
