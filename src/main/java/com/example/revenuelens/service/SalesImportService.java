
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

    // Backward-compatible signature for Sales imports
    public ImportResultDTO importSalesFile(
            MultipartFile file,
            Long businessId,
            String email) {
        return importFile(file, businessId, "Sales", email);
    }

    // Import Sales, Products, or Customers data from CSV or Excel
    public ImportResultDTO importFile(
            MultipartFile file,
            Long businessId,
            String importType,
            String email) {

        Business business = businessRepository
                .findByIdAndOwnerEmail(businessId, email)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Business not found or you do not have access"));

        String normalizedType = normalizeImportType(importType);
        String fileName = file != null && file.getOriginalFilename() != null
                ? file.getOriginalFilename()
                : "unknown";

        DataImport dataImport = new DataImport();
        dataImport.setFileName(fileName);
        dataImport.setImportType(normalizedType);
        dataImport.setBusiness(business);
        dataImport.setStatus("PENDING");
        dataImport = dataImportRepository.save(dataImport);

        List<String> errors = new ArrayList<>();
        int totalRows = 0;

        try {
            List<Map<String, String>> rows = parserService.parseFile(file);
            totalRows = rows.size();

            if (rows.isEmpty()) {
                throw new InvalidRequestException("The uploaded file contains no data rows");
            }

            int successfulRows;
            if ("Products".equals(normalizedType)) {
                successfulRows = processProductRows(rows, business, errors);
            } else if ("Customers".equals(normalizedType)) {
                successfulRows = processCustomerRows(rows, business, errors);
            } else {
                successfulRows = processSalesRows(rows, business, errors);
            }

            int failedRows = totalRows - successfulRows;
            String status = failedRows == 0
                    ? "COMPLETED"
                    : (successfulRows > 0 ? "PARTIAL" : "FAILED");
            String errorDetails = errors.isEmpty() ? null : String.join("\n", errors);

            dataImport.setTotalRows(totalRows);
            dataImport.setSuccessfulRows(successfulRows);
            dataImport.setFailedRows(failedRows);
            dataImport.setStatus(status);
            dataImport.setErrorDetails(errorDetails);
            dataImportRepository.save(dataImport);

            String summaryMessage = successfulRows > 0
                    ? normalizedType + " import finished: " + successfulRows + " imported, " + failedRows + " failed."
                    : "No rows could be imported. Review the row errors.";

            return new ImportResultDTO(
                    dataImport.getId(),
                    dataImport.getFileName(),
                    normalizedType,
                    status,
                    totalRows,
                    successfulRows,
                    failedRows,
                    summaryMessage,
                    errorDetails
            );

        } catch (Exception exception) {
            dataImport.setTotalRows(totalRows);
            dataImport.setSuccessfulRows(0);
            dataImport.setFailedRows(totalRows);
            dataImport.setStatus("FAILED");
            dataImport.setErrorDetails(exception.getMessage());
            dataImportRepository.save(dataImport);

            return new ImportResultDTO(
                    dataImport.getId(),
                    dataImport.getFileName(),
                    normalizedType,
                    "FAILED",
                    totalRows,
                    0,
                    totalRows,
                    exception.getMessage(),
                    exception.getMessage()
            );
        }
    }

    private String normalizeImportType(String importType) {
        if (importType == null) {
            return "Sales";
        }
        String clean = importType.trim().toLowerCase(Locale.ROOT);
        if ("products".equals(clean)) return "Products";
        if ("customers".equals(clean)) return "Customers";
        if ("sales".equals(clean)) return "Sales";
        throw new InvalidRequestException("Unsupported import type: " + importType);
    }

    private int processSalesRows(List<Map<String, String>> rows, Business business, List<String> errors) {
        validateHeaders(rows.get(0), Arrays.asList(
                "orderid", "transactiondate", "quantity", "unitprice", "unitcost", "region"
        ));

        List<SalesTransaction> validTransactions = new ArrayList<>();
        Set<String> seenOrderIds = new HashSet<>();

        for (int i = 0; i < rows.size(); i++) {
            Map<String, String> row = rows.get(i);
            try {
                SalesTransaction transaction = convertRowToTransaction(row, business, seenOrderIds);
                validTransactions.add(transaction);
            } catch (Exception exception) {
                errors.add("Row " + (i + 2) + ": " + exception.getMessage());
            }
        }

        if (!validTransactions.isEmpty()) {
            transactionRepository.saveAll(validTransactions);
        }
        return validTransactions.size();
    }

    private int processProductRows(List<Map<String, String>> rows, Business business, List<String> errors) {
        Map<String, String> firstRow = rows.get(0);
        if (!firstRow.containsKey("name") || !firstRow.containsKey("sku")) {
            throw new InvalidRequestException("Missing required columns: name, sku");
        }
        if (!firstRow.containsKey("price") && !firstRow.containsKey("costprice")) {
            throw new InvalidRequestException("Missing required column: price (or costprice)");
        }

        List<Product> validProducts = new ArrayList<>();
        Set<String> seenSkus = new HashSet<>();

        for (int i = 0; i < rows.size(); i++) {
            Map<String, String> row = rows.get(i);
            try {
                String name = row.get("name");
                String sku = row.get("sku");
                String category = row.getOrDefault("category", "General");
                String priceRaw = row.containsKey("price") ? row.get("price") : row.get("costprice");
                String stockRaw = row.getOrDefault("stock", "0");

                if (name == null || name.isBlank()) throw new InvalidRequestException("Product name is required");
                if (sku == null || sku.isBlank()) throw new InvalidRequestException("SKU is required");

                String normalizedSku = sku.trim().toUpperCase(Locale.ROOT);
                if (!seenSkus.add(normalizedSku)
                        || productRepository.findByBusinessIdAndSkuIgnoreCase(business.getId(), sku.trim()).isPresent()
                        || productRepository.findByBusinessIdAndSku(business.getId(), sku.trim()).isPresent()) {
                    throw new InvalidRequestException("Duplicate product SKU: " + sku.trim());
                }

                BigDecimal price;
                try {
                    price = new BigDecimal(priceRaw);
                } catch (Exception e) {
                    throw new InvalidRequestException("Price must be a valid number");
                }
                if (price.compareTo(BigDecimal.ZERO) < 0) {
                    throw new InvalidRequestException("Price cannot be negative");
                }

                int stock = 0;
                if (stockRaw != null && !stockRaw.isBlank()) {
                    try {
                        stock = Integer.parseInt(stockRaw);
                    } catch (Exception e) {
                        throw new InvalidRequestException("Stock must be a whole number");
                    }
                    if (stock < 0) throw new InvalidRequestException("Stock cannot be negative");
                }

                Product product = new Product();
                product.setName(name.trim());
                product.setSku(sku.trim());
                product.setCategory((category == null || category.isBlank()) ? "General" : category.trim());
                product.setCostPrice(price);
                product.setStock(stock);
                product.setBusiness(business);
                validProducts.add(product);
            } catch (Exception exception) {
                errors.add("Row " + (i + 2) + ": " + exception.getMessage());
            }
        }

        if (!validProducts.isEmpty()) {
            productRepository.saveAll(validProducts);
        }
        return validProducts.size();
    }

    private int processCustomerRows(List<Map<String, String>> rows, Business business, List<String> errors) {
        validateHeaders(rows.get(0), Arrays.asList("name", "email"));

        List<Customer> validCustomers = new ArrayList<>();
        Set<String> seenExternalIds = new HashSet<>();
        Set<String> seenEmails = new HashSet<>();

        for (int i = 0; i < rows.size(); i++) {
            Map<String, String> row = rows.get(i);
            try {
                String name = row.get("name");
                String emailValue = row.get("email");
                String phone = row.getOrDefault("phone", "");
                String type = row.getOrDefault("type", "Individual");
                String externalId = row.get("externalcustomerid");

                if (name == null || name.isBlank()) throw new InvalidRequestException("Customer name is required");
                if (emailValue == null || emailValue.isBlank() || !emailValue.contains("@")) {
                    throw new InvalidRequestException("Valid email address is required");
                }

                String cleanEmail = emailValue.trim().toLowerCase(Locale.ROOT);
                String cleanExternalId = (externalId == null || externalId.isBlank()) ? cleanEmail : externalId.trim();

                if (!seenEmails.add(cleanEmail) || customerRepository.findByBusinessIdAndEmailIgnoreCase(business.getId(), cleanEmail).isPresent()) {
                    throw new InvalidRequestException("Duplicate customer email: " + emailValue.trim());
                }
                if (!seenExternalIds.add(cleanExternalId.toLowerCase(Locale.ROOT))
                        || customerRepository.findByBusinessIdAndExternalCustomerIdIgnoreCase(business.getId(), cleanExternalId).isPresent()
                        || customerRepository.findByBusinessIdAndExternalCustomerId(business.getId(), cleanExternalId).isPresent()) {
                    throw new InvalidRequestException("Duplicate external customer ID: " + cleanExternalId);
                }

                Customer customer = new Customer();
                customer.setName(name.trim());
                customer.setEmail(emailValue.trim());
                customer.setPhone(phone != null ? phone.trim() : "");
                customer.setType("Business".equalsIgnoreCase(type) ? "Business" : "Individual");
                customer.setExternalCustomerId(cleanExternalId);
                customer.setBusiness(business);
                validCustomers.add(customer);
            } catch (Exception exception) {
                errors.add("Row " + (i + 2) + ": " + exception.getMessage());
            }
        }

        if (!validCustomers.isEmpty()) {
            customerRepository.saveAll(validCustomers);
        }
        return validCustomers.size();
    }

    private void validateHeaders(Map<String, String> row, List<String> requiredHeaders) {
        for (String header : requiredHeaders) {
            if (!row.containsKey(header)) {
                throw new InvalidRequestException("Missing required column: " + header);
            }
        }
    }

    private SalesTransaction convertRowToTransaction(
            Map<String, String> row,
            Business business,
            Set<String> seenOrderIds) {

        String orderId = row.get("orderid");
        if (orderId == null || orderId.isBlank()) {
            throw new InvalidRequestException("Order ID is required");
        }
        String trimmedOrderId = orderId.trim();
        if (!seenOrderIds.add(trimmedOrderId.toLowerCase(Locale.ROOT))
                || transactionRepository.existsByBusinessIdAndExternalOrderId(business.getId(), trimmedOrderId)) {
            throw new InvalidRequestException("Duplicate order ID already exists: " + trimmedOrderId);
        }

        LocalDate transactionDate;
        try {
            transactionDate = LocalDate.parse(row.get("transactiondate").trim());
        } catch (Exception exception) {
            throw new InvalidRequestException("Invalid transaction date. Use yyyy-MM-dd format");
        }

        int quantity;
        try {
            quantity = Integer.parseInt(row.get("quantity").trim());
        } catch (Exception exception) {
            throw new InvalidRequestException("Quantity must be a valid whole number");
        }

        BigDecimal unitPrice;
        BigDecimal unitCost;
        try {
            unitPrice = new BigDecimal(row.get("unitprice").trim());
            unitCost = new BigDecimal(row.get("unitcost").trim());
        } catch (Exception exception) {
            throw new InvalidRequestException("Unit price and unit cost must be valid numbers");
        }

        String region = row.get("region");
        if (quantity <= 0) {
            throw new InvalidRequestException("Quantity must be greater than zero");
        }
        if (unitPrice.compareTo(BigDecimal.ZERO) < 0 || unitCost.compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidRequestException("Price and cost cannot be negative");
        }
        if (region == null || region.isBlank()) {
            throw new InvalidRequestException("Region is required");
        }

        SalesTransaction transaction = new SalesTransaction();
        transaction.setExternalOrderId(trimmedOrderId);
        transaction.setTransactionDate(transactionDate);
        transaction.setQuantity(quantity);
        transaction.setUnitPrice(unitPrice);
        transaction.setUnitCost(unitCost);
        transaction.setRegion(region.trim());
        transaction.setStatus(nonBlankOrDefault(row.get("status"), "Completed"));
        transaction.setPaymentMethod(nonBlankOrDefault(row.get("paymentmethod"), "Bank Transfer"));
        transaction.setBusiness(business);

        String productSku = row.get("productsku");
        String productName = row.get("productname");
        if (productSku != null && !productSku.isBlank()) {
            String cleanSku = productSku.trim();
            Product product = productRepository
                    .findByBusinessIdAndSkuIgnoreCase(business.getId(), cleanSku)
                    .or(() -> productRepository.findByBusinessIdAndSku(business.getId(), cleanSku))
                    .orElseThrow(() -> new InvalidRequestException("Product not found with SKU: " + cleanSku));
            transaction.setProduct(product);
            transaction.setProductName(product.getName());
        } else if (productName != null && !productName.isBlank()) {
            transaction.setProductName(productName.trim());
            productRepository.findByBusinessIdAndNameIgnoreCase(business.getId(), productName.trim())
                    .stream().findFirst().ifPresent(transaction::setProduct);
        }

        String customerId = row.get("customerid");
        String customerName = row.get("customername");
        if (customerId != null && !customerId.isBlank()) {
            String cleanCustId = customerId.trim();
            Customer customer = customerRepository
                    .findByBusinessIdAndExternalCustomerIdIgnoreCase(business.getId(), cleanCustId)
                    .or(() -> customerRepository.findByBusinessIdAndExternalCustomerId(business.getId(), cleanCustId))
                    .orElseThrow(() -> new InvalidRequestException("Customer not found with ID: " + cleanCustId));
            transaction.setCustomer(customer);
            transaction.setCustomerName(customer.getName());
        } else if (customerName != null && !customerName.isBlank()) {
            transaction.setCustomerName(customerName.trim());
            customerRepository.findByBusinessIdAndNameIgnoreCase(business.getId(), customerName.trim())
                    .stream().findFirst().ifPresent(transaction::setCustomer);
        }

        return transaction;
    }

    private String nonBlankOrDefault(String value, String fallback) {
        return (value == null || value.isBlank()) ? fallback : value.trim();
    }
}
