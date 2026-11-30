
package com.example.revenuelens.service;

import com.example.revenuelens.dto.ImportResultDTO;

import com.example.revenuelens.entity.Business;
import com.example.revenuelens.entity.Customer;
import com.example.revenuelens.entity.DataImport;
import com.example.revenuelens.entity.Product;
import com.example.revenuelens.entity.SalesTransaction;

import com.example.revenuelens.repository.BusinessRepository;
import com.example.revenuelens.repository.CustomerRepository;
import com.example.revenuelens.repository.DataImportRepository;
import com.example.revenuelens.repository.ProductRepository;
import com.example.revenuelens.repository.SalesTransactionRepository;

import com.example.revenuelens.exception.ResourceNotFoundException;
import com.example.revenuelens.exception.InvalidRequestException;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Service
public class SalesImportService {

    private final SalesFileParserService parserService;
    private final BusinessRepository businessRepository;
    private final DataImportRepository dataImportRepository;
    private final SalesTransactionRepository transactionRepository;
    private final ProductRepository productRepository;
    private final CustomerRepository customerRepository;

    public SalesImportService(
            SalesFileParserService parserService,
            BusinessRepository businessRepository,
            DataImportRepository dataImportRepository,
            SalesTransactionRepository transactionRepository,
            ProductRepository productRepository,
            CustomerRepository customerRepository) {

        this.parserService = parserService;
        this.businessRepository = businessRepository;
        this.dataImportRepository = dataImportRepository;
        this.transactionRepository = transactionRepository;
        this.productRepository = productRepository;
        this.customerRepository = customerRepository;
    }

    // Import sales data from CSV or Excel
    public ImportResultDTO importSalesFile(
            MultipartFile file,
            Long businessId,
            String email) {

        // Verify business ownership
        Business business = businessRepository
                .findByIdAndOwnerEmail(businessId, email)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Business not found or you do not have access"));

        String fileName = file != null
                ? file.getOriginalFilename()
                : "unknown";

        // Create import history record
        DataImport dataImport = new DataImport();

        dataImport.setFileName(
                fileName != null ? fileName : "unknown");

        dataImport.setBusiness(business);
        dataImport.setStatus("PENDING");

        dataImport = dataImportRepository.save(dataImport);

        List<SalesTransaction> validTransactions = new ArrayList<>();
        List<String> errors = new ArrayList<>();

        int totalRows = 0;

        try {

            // Parse uploaded file
            List<Map<String, String>> rows =
                    parserService.parseFile(file);

            totalRows = rows.size();

            if (rows.isEmpty()) {
                throw new InvalidRequestException(
                        "The uploaded file contains no data rows");
            }

            // Validate required columns
            validateHeaders(rows.get(0));

            // Process each row
            for (int i = 0; i < rows.size(); i++) {

                Map<String, String> row = rows.get(i);

                try {

                    SalesTransaction transaction =
                            convertRowToTransaction(row, business);

                    validTransactions.add(transaction);

                } catch (Exception exception) {

                    errors.add(
                            "Row " + (i + 2) + ": "
                                    + exception.getMessage());
                }
            }

            // Save valid transactions
            if (!validTransactions.isEmpty()) {
                transactionRepository.saveAll(validTransactions);
            }

            int successfulRows = validTransactions.size();
            int failedRows = totalRows - successfulRows;

            String status;

            if (failedRows == 0) {
                status = "COMPLETED";
            } else if (successfulRows > 0) {
                status = "PARTIAL";
            } else {
                status = "FAILED";
            }

            // Update import history
            dataImport.setTotalRows(totalRows);
            dataImport.setSuccessfulRows(successfulRows);
            dataImport.setFailedRows(failedRows);
            dataImport.setStatus(status);

            if (!errors.isEmpty()) {
                dataImport.setErrorDetails(
                        String.join("\n", errors));
            }

            dataImportRepository.save(dataImport);

            return new ImportResultDTO(
                    dataImport.getId(),
                    dataImport.getFileName(),
                    status,
                    totalRows,
                    successfulRows,
                    failedRows,
                    "Sales file processed successfully"
            );

        } catch (Exception exception) {

            // Record failed import
            dataImport.setTotalRows(totalRows);
            dataImport.setSuccessfulRows(0);
            dataImport.setFailedRows(totalRows);
            dataImport.setStatus("FAILED");
            dataImport.setErrorDetails(exception.getMessage());

            dataImportRepository.save(dataImport);

            return new ImportResultDTO(
                    dataImport.getId(),
                    dataImport.getFileName(),
                    "FAILED",
                    totalRows,
                    0,
                    totalRows,
                    exception.getMessage()
            );
        }
    }

    // Validate required CSV/Excel columns
    private void validateHeaders(Map<String, String> row) {

        List<String> requiredHeaders = Arrays.asList(
                "orderid",
                "transactiondate",
                "quantity",
                "unitprice",
                "unitcost",
                "region"
        );

        for (String header : requiredHeaders) {

            if (!row.containsKey(header)) {
                throw new InvalidRequestException(
                        "Missing required column: " + header);
            }
        }
    }

    // Convert one imported row into a sales transaction
    private SalesTransaction convertRowToTransaction(
            Map<String, String> row,
            Business business) {

        String orderId = row.get("orderid");

        if (orderId == null || orderId.isBlank()) {
            throw new InvalidRequestException(
                    "Order ID is required");
        }

        LocalDate transactionDate;

        try {
            transactionDate =
                    LocalDate.parse(row.get("transactiondate"));
        } catch (Exception exception) {
            throw new InvalidRequestException(
                    "Invalid transaction date. Use yyyy-MM-dd format");
        }

        int quantity;

        try {
            quantity = Integer.parseInt(row.get("quantity"));
        } catch (Exception exception) {
            throw new InvalidRequestException(
                    "Quantity must be a valid whole number");
        }

        BigDecimal unitPrice;
        BigDecimal unitCost;

        try {
            unitPrice = new BigDecimal(row.get("unitprice"));
            unitCost = new BigDecimal(row.get("unitcost"));
        } catch (Exception exception) {
            throw new InvalidRequestException(
                    "Unit price and unit cost must be valid numbers");
        }

        String region = row.get("region");

        if (quantity <= 0) {
            throw new InvalidRequestException(
                    "Quantity must be greater than zero");
        }

        if (unitPrice.compareTo(BigDecimal.ZERO) < 0
                || unitCost.compareTo(BigDecimal.ZERO) < 0) {

            throw new InvalidRequestException(
                    "Price and cost cannot be negative");
        }

        if (region == null || region.isBlank()) {
            throw new InvalidRequestException(
                    "Region is required");
        }

        SalesTransaction transaction =
                new SalesTransaction();

        transaction.setExternalOrderId(orderId);
        transaction.setTransactionDate(transactionDate);
        transaction.setQuantity(quantity);
        transaction.setUnitPrice(unitPrice);
        transaction.setUnitCost(unitCost);
        transaction.setRegion(region);
        transaction.setBusiness(business);

        // Find and associate an existing product using SKU
        String productSku = row.get("productsku");

        if (productSku != null && !productSku.isBlank()) {

            Product product = productRepository
                    .findByBusinessIdAndSku(
                            business.getId(), productSku)
                    .orElseThrow(() -> new InvalidRequestException(
                            "Product not found with SKU: "
                                    + productSku));

            transaction.setProduct(product);
        }

        // Find and associate an existing customer using external ID
        String customerId = row.get("customerid");

        if (customerId != null && !customerId.isBlank()) {

            Customer customer = customerRepository
                    .findByBusinessIdAndExternalCustomerId(
                            business.getId(), customerId)
                    .orElseThrow(() -> new InvalidRequestException(
                            "Customer not found with ID: "
                                    + customerId));

            transaction.setCustomer(customer);
        }

        return transaction;
    }
}
