package com.example.revenuelens.service;

import com.example.revenuelens.dto.CustomerPerformanceDTO;
import com.example.revenuelens.dto.DashboardSummaryDTO;
import com.example.revenuelens.dto.ProductPerformanceDTO;
import com.example.revenuelens.dto.RegionPerformanceDTO;
import com.example.revenuelens.entity.Business;
import com.example.revenuelens.entity.SalesTransaction;
import com.example.revenuelens.exception.InvalidRequestException;
import com.example.revenuelens.exception.ResourceNotFoundException;
import com.example.revenuelens.repository.BusinessRepository;
import com.example.revenuelens.repository.SalesTransactionRepository;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class ReportService {

    private final BusinessRepository businessRepository;
    private final SalesAnalyticsService analyticsService;
    private final SalesTransactionRepository transactionRepository;

    public ReportService(
            BusinessRepository businessRepository,
            SalesAnalyticsService analyticsService,
            SalesTransactionRepository transactionRepository) {
        this.businessRepository = businessRepository;
        this.analyticsService = analyticsService;
        this.transactionRepository = transactionRepository;
    }

    public GeneratedReport generateReport(
            Long businessId,
            String reportType,
            String format,
            LocalDate startDate,
            LocalDate endDate,
            String email) {
        return generateReport(businessId, reportType, format, startDate, endDate, null, null, null, email);
    }

    public GeneratedReport generateReport(
            Long businessId,
            String reportType,
            String format,
            LocalDate startDate,
            LocalDate endDate,
            String category,
            String product,
            String region,
            String email) {

        Business business = businessRepository.findByIdAndOwnerEmail(businessId, email)
                .orElseThrow(() -> new ResourceNotFoundException("Business not found or you do not have access"));

        if ((startDate == null) != (endDate == null)) {
            throw new InvalidRequestException("Both startDate and endDate must be provided together");
        }
        if (startDate != null && startDate.isAfter(endDate)) {
            throw new InvalidRequestException("startDate cannot be after endDate");
        }

        String normalizedType = normalizeReportType(reportType);
        String normalizedFormat = normalizeFormat(format);

        ReportPayload payload = collectReportPayload(
                business, normalizedType, startDate, endDate, category, product, region, email);

        String slug = normalizedType + "-" + businessId;
        return switch (normalizedFormat) {
            case "csv" -> new GeneratedReport(
                    exportCsv(payload),
                    "text/csv; charset=utf-8",
                    slug + ".csv");
            case "excel" -> new GeneratedReport(
                    exportExcel(payload),
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    slug + ".xlsx");
            case "pdf" -> new GeneratedReport(
                    exportPdf(payload),
                    "application/pdf",
                    slug + ".pdf");
            default -> throw new InvalidRequestException("Unsupported report format: " + format);
        };
    }

    private ReportPayload collectReportPayload(
            Business business,
            String reportType,
            LocalDate startDate,
            LocalDate endDate,
            String category,
            String product,
            String region,
            String email) {

        boolean filtered = startDate != null && endDate != null;
        Long businessId = business.getId();

        String categoryFilter = normalizeFilterValue(category);
        String productFilter = normalizeFilterValue(product);
        String regionFilter = normalizeFilterValue(region);
        boolean hasDimensionFilters = categoryFilter != null || productFilter != null || regionFilter != null;

        List<SalesTransaction> rawTransactions = filtered
                ? transactionRepository.findByBusinessIdAndTransactionDateBetweenOrderByTransactionDateDescIdDesc(
                        businessId, startDate, endDate)
                : transactionRepository.findByBusinessIdOrderByTransactionDateDescIdDesc(businessId);

        List<SalesTransaction> transactions = hasDimensionFilters
                ? rawTransactions.stream()
                        .filter(t -> matchesDimensionFilters(t, categoryFilter, productFilter, regionFilter))
                        .toList()
                : rawTransactions;

        DashboardSummaryDTO summary;
        List<ProductPerformanceDTO> products;
        List<RegionPerformanceDTO> regions;
        List<CustomerPerformanceDTO> customers;

        if (!hasDimensionFilters) {
            summary = filtered
                    ? analyticsService.getDashboardSummaryByDateRange(businessId, startDate, endDate, email)
                    : analyticsService.getDashboardSummary(businessId, email);
            products = filtered
                    ? analyticsService.getProductPerformanceByDateRange(businessId, startDate, endDate, email)
                    : analyticsService.getProductPerformance(businessId, email);
            regions = filtered
                    ? analyticsService.getRegionPerformanceByDateRange(businessId, startDate, endDate, email)
                    : analyticsService.getRegionPerformance(businessId, email);
            customers = filtered
                    ? analyticsService.getCustomerPerformanceByDateRange(businessId, startDate, endDate, email)
                    : analyticsService.getCustomerPerformance(businessId, email);
        } else {
            List<SalesTransaction> activeTxns = transactions.stream()
                    .filter(t -> t.getStatus() == null || !"cancelled".equalsIgnoreCase(t.getStatus().trim()))
                    .toList();
            summary = aggregateSummary(activeTxns);
            products = aggregateProducts(activeTxns);
            regions = aggregateRegions(activeTxns);
            customers = aggregateCustomers(activeTxns);
        }

        List<String> periodParts = new ArrayList<>();
        periodParts.add(filtered ? (startDate + " to " + endDate) : "All Time");
        if (categoryFilter != null) periodParts.add("Category: " + categoryFilter);
        if (productFilter != null) periodParts.add("Product: " + productFilter);
        if (regionFilter != null) periodParts.add("Region: " + regionFilter);

        return new ReportPayload(
                business.getName(),
                reportType,
                String.join(" | ", periodParts),
                summary,
                products,
                regions,
                customers,
                transactions);
    }

    private String normalizeFilterValue(String value) {
        if (value == null || value.isBlank() || "all".equalsIgnoreCase(value.trim())) {
            return null;
        }
        return value.trim();
    }

    private boolean matchesDimensionFilters(
            SalesTransaction t, String categoryFilter, String productFilter, String regionFilter) {
        if (categoryFilter != null) {
            String txnCat = (t.getProduct() != null && t.getProduct().getCategory() != null && !t.getProduct().getCategory().isBlank())
                    ? t.getProduct().getCategory().trim()
                    : "General";
            if (!txnCat.equalsIgnoreCase(categoryFilter)) {
                return false;
            }
        }
        if (productFilter != null) {
            String txnProd = nonBlank(
                    t.getProductName(),
                    t.getProduct() != null ? t.getProduct().getName() : "");
            if (!txnProd.trim().equalsIgnoreCase(productFilter)) {
                return false;
            }
        }
        if (regionFilter != null) {
            String txnRegion = nonBlank(t.getRegion(), "General").trim();
            if (!txnRegion.equalsIgnoreCase(regionFilter)) {
                return false;
            }
        }
        return true;
    }

    private DashboardSummaryDTO aggregateSummary(List<SalesTransaction> txns) {
        BigDecimal totalRevenue = BigDecimal.ZERO;
        BigDecimal totalCost = BigDecimal.ZERO;
        long totalUnits = 0L;
        Set<String> orders = new LinkedHashSet<>();
        Set<String> customers = new LinkedHashSet<>();

        for (SalesTransaction t : txns) {
            BigDecimal qty = BigDecimal.valueOf(t.getQuantity() != null ? t.getQuantity() : 0);
            BigDecimal price = t.getUnitPrice() != null ? t.getUnitPrice() : BigDecimal.ZERO;
            BigDecimal cost = t.getUnitCost() != null ? t.getUnitCost() : BigDecimal.ZERO;
            totalRevenue = totalRevenue.add(qty.multiply(price));
            totalCost = totalCost.add(qty.multiply(cost));
            totalUnits += (t.getQuantity() != null ? t.getQuantity() : 0);
            if (t.getExternalOrderId() != null) {
                orders.add(t.getExternalOrderId());
            }
            if (t.getCustomer() != null && t.getCustomer().getId() != null) {
                customers.add("ID:" + t.getCustomer().getId());
            } else if (t.getCustomerName() != null && !t.getCustomerName().isBlank()) {
                customers.add("NAME:" + t.getCustomerName().trim().toLowerCase(Locale.ROOT));
            }
        }

        BigDecimal totalProfit = totalRevenue.subtract(totalCost);
        BigDecimal profitMargin = totalRevenue.compareTo(BigDecimal.ZERO) > 0
                ? totalProfit.multiply(BigDecimal.valueOf(100)).divide(totalRevenue, 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        return new DashboardSummaryDTO(
                totalRevenue,
                totalCost,
                totalProfit,
                profitMargin,
                (long) orders.size(),
                totalUnits,
                (long) customers.size()
        );
    }

    private List<ProductPerformanceDTO> aggregateProducts(List<SalesTransaction> txns) {
        record ProdAcc(Long id, String name, String category, long units, BigDecimal rev, BigDecimal cost) {}
        Map<String, ProdAcc> map = new LinkedHashMap<>();
        for (SalesTransaction t : txns) {
            Long pId = t.getProduct() != null ? t.getProduct().getId() : null;
            String pName = t.getProduct() != null && t.getProduct().getName() != null
                    ? t.getProduct().getName()
                    : nonBlank(t.getProductName(), "Unassigned Product");
            String pCat = t.getProduct() != null && t.getProduct().getCategory() != null && !t.getProduct().getCategory().isBlank()
                    ? t.getProduct().getCategory()
                    : "General";
            String key = pName.toLowerCase(Locale.ROOT) + "|" + pCat.toLowerCase(Locale.ROOT);
            long qty = t.getQuantity() != null ? t.getQuantity() : 0;
            BigDecimal rev = BigDecimal.valueOf(qty).multiply(t.getUnitPrice() != null ? t.getUnitPrice() : BigDecimal.ZERO);
            BigDecimal cost = BigDecimal.valueOf(qty).multiply(t.getUnitCost() != null ? t.getUnitCost() : BigDecimal.ZERO);
            ProdAcc prev = map.get(key);
            if (prev == null) {
                map.put(key, new ProdAcc(pId, pName, pCat, qty, rev, cost));
            } else {
                map.put(key, new ProdAcc(prev.id != null ? prev.id : pId, pName, pCat,
                        prev.units + qty, prev.rev.add(rev), prev.cost.add(cost)));
            }
        }
        return map.values().stream()
                .map(a -> new ProductPerformanceDTO(a.id, a.name, a.category, a.units, a.rev, a.cost, a.rev.subtract(a.cost)))
                .sorted((a, b) -> b.getTotalRevenue().compareTo(a.getTotalRevenue()))
                .toList();
    }

    private List<RegionPerformanceDTO> aggregateRegions(List<SalesTransaction> txns) {
        record RegAcc(String region, Set<String> orders, long units, BigDecimal rev, BigDecimal cost) {}
        Map<String, RegAcc> map = new LinkedHashMap<>();
        for (SalesTransaction t : txns) {
            String reg = nonBlank(t.getRegion(), "General").trim();
            long qty = t.getQuantity() != null ? t.getQuantity() : 0;
            BigDecimal rev = BigDecimal.valueOf(qty).multiply(t.getUnitPrice() != null ? t.getUnitPrice() : BigDecimal.ZERO);
            BigDecimal cost = BigDecimal.valueOf(qty).multiply(t.getUnitCost() != null ? t.getUnitCost() : BigDecimal.ZERO);
            RegAcc prev = map.computeIfAbsent(reg, k -> new RegAcc(k, new LinkedHashSet<>(), 0L, BigDecimal.ZERO, BigDecimal.ZERO));
            if (t.getExternalOrderId() != null) {
                prev.orders.add(t.getExternalOrderId());
            }
            map.put(reg, new RegAcc(reg, prev.orders, prev.units + qty, prev.rev.add(rev), prev.cost.add(cost)));
        }
        return map.values().stream()
                .map(a -> new RegionPerformanceDTO(a.region, (long) a.orders.size(), a.units, a.rev, a.cost, a.rev.subtract(a.cost)))
                .sorted((a, b) -> b.getTotalRevenue().compareTo(a.getTotalRevenue()))
                .toList();
    }

    private List<CustomerPerformanceDTO> aggregateCustomers(List<SalesTransaction> txns) {
        record CustAcc(Long id, String name, String email, Set<String> orders, long units, BigDecimal spent) {}
        Map<String, CustAcc> map = new LinkedHashMap<>();
        for (SalesTransaction t : txns) {
            Long cId = t.getCustomer() != null ? t.getCustomer().getId() : null;
            String cName = t.getCustomer() != null && t.getCustomer().getName() != null
                    ? t.getCustomer().getName()
                    : nonBlank(t.getCustomerName(), "Walk-in Customer");
            String cEmail = t.getCustomer() != null && t.getCustomer().getEmail() != null ? t.getCustomer().getEmail() : "";
            String key = cName.toLowerCase(Locale.ROOT) + "|" + cEmail.toLowerCase(Locale.ROOT);
            long qty = t.getQuantity() != null ? t.getQuantity() : 0;
            BigDecimal rev = BigDecimal.valueOf(qty).multiply(t.getUnitPrice() != null ? t.getUnitPrice() : BigDecimal.ZERO);
            CustAcc prev = map.computeIfAbsent(key, k -> new CustAcc(cId, cName, cEmail, new LinkedHashSet<>(), 0L, BigDecimal.ZERO));
            if (t.getExternalOrderId() != null) {
                prev.orders.add(t.getExternalOrderId());
            }
            map.put(key, new CustAcc(prev.id != null ? prev.id : cId, cName, cEmail, prev.orders, prev.units + qty, prev.spent.add(rev)));
        }
        return map.values().stream()
                .map(a -> new CustomerPerformanceDTO(a.id, a.name, a.email, (long) a.orders.size(), a.units, a.spent))
                .sorted((a, b) -> b.getTotalRevenue().compareTo(a.getTotalRevenue()))
                .toList();
    }

    private String normalizeReportType(String reportType) {
        if (reportType == null || reportType.isBlank()) {
            return "revenue-summary";
        }
        return reportType.trim().toLowerCase(Locale.ROOT).replace(" ", "-");
    }

    private String normalizeFormat(String format) {
        if (format == null || format.isBlank()) {
            return "pdf";
        }
        String f = format.trim().toLowerCase(Locale.ROOT);
        if (f.equals("xlsx") || f.equals("excel")) return "excel";
        if (f.equals("csv")) return "csv";
        if (f.equals("pdf")) return "pdf";
        throw new InvalidRequestException("Unsupported report format: " + format);
    }

    private byte[] exportCsv(ReportPayload payload) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream();
             OutputStreamWriter writer = new OutputStreamWriter(out, StandardCharsets.UTF_8);
             CSVPrinter printer = new CSVPrinter(writer, CSVFormat.DEFAULT)) {

            printer.printRecord("RevenueLens Report", formatReportTitle(payload.reportType));
            printer.printRecord("Business", payload.businessName);
            printer.printRecord("Reporting Period", payload.periodLabel);
            printer.printRecord("Generated Date", LocalDate.now().toString());
            printer.println();

            printer.printRecord("Executive Summary", "Value");
            printer.printRecord("Total Revenue (INR)", fmtDec(payload.summary.getTotalRevenue()));
            printer.printRecord("Total Cost (INR)", fmtDec(payload.summary.getTotalCost()));
            printer.printRecord("Total Profit (INR)", fmtDec(payload.summary.getTotalProfit()));
            printer.printRecord("Profit Margin (%)", fmtDec(payload.summary.getProfitMargin()));
            printer.printRecord("Total Orders", payload.summary.getTotalOrders());
            printer.printRecord("Total Units Sold", payload.summary.getTotalUnitsSold());
            printer.printRecord("Active Customers", payload.summary.getTotalCustomers());
            printer.println();

            if (!"customer-analysis".equals(payload.reportType)) {
                printer.printRecord("Product Performance");
                printer.printRecord("Product", "Category", "Units Sold", "Revenue (INR)", "Cost (INR)", "Profit (INR)");
                for (ProductPerformanceDTO p : payload.products) {
                    printer.printRecord(p.getProductName(), p.getCategory(), p.getUnitsSold(),
                            fmtDec(p.getTotalRevenue()), fmtDec(p.getTotalCost()), fmtDec(p.getTotalProfit()));
                }
                printer.println();

                printer.printRecord("Regional Performance");
                printer.printRecord("Region", "Orders", "Units Sold", "Revenue (INR)", "Profit (INR)");
                for (RegionPerformanceDTO r : payload.regions) {
                    printer.printRecord(r.getRegion(), r.getTotalOrders(), r.getUnitsSold(),
                            fmtDec(r.getTotalRevenue()), fmtDec(r.getTotalProfit()));
                }
                printer.println();
            }

            if ("customer-analysis".equals(payload.reportType) || "revenue-summary".equals(payload.reportType)) {
                printer.printRecord("Customer Performance");
                printer.printRecord("Customer", "Email", "Orders", "Units Purchased", "Total Revenue (INR)");
                for (CustomerPerformanceDTO c : payload.customers) {
                    printer.printRecord(c.getCustomerName(), c.getEmail(), c.getTotalOrders(),
                            c.getTotalUnitsPurchased(), fmtDec(c.getTotalRevenue()));
                }
                printer.println();
            }

            if ("sales-performance".equals(payload.reportType) || "revenue-summary".equals(payload.reportType)) {
                printer.printRecord("Sales Transactions");
                printer.printRecord("Order ID", "Date", "Customer", "Product", "Quantity", "Unit Price (INR)", "Amount (INR)", "Region", "Status", "Payment Method");
                for (SalesTransaction t : payload.transactions) {
                    BigDecimal amount = t.getUnitPrice().multiply(BigDecimal.valueOf(t.getQuantity()));
                    printer.printRecord(t.getExternalOrderId(), t.getTransactionDate(),
                            nonBlank(t.getCustomerName(), "-"), nonBlank(t.getProductName(), "-"),
                            t.getQuantity(), fmtDec(t.getUnitPrice()), fmtDec(amount),
                            nonBlank(t.getRegion(), "General"), nonBlank(t.getStatus(), "Completed"),
                            nonBlank(t.getPaymentMethod(), "-"));
                }
            }

            printer.flush();
            return out.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to generate CSV report", exception);
        }
    }

    private byte[] exportExcel(ReportPayload payload) {
        try (Workbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            Sheet summarySheet = workbook.createSheet("Summary");
            addRow(summarySheet, 0, headerStyle, "RevenueLens Report", formatReportTitle(payload.reportType));
            addRow(summarySheet, 1, null, "Business", payload.businessName);
            addRow(summarySheet, 2, null, "Reporting Period", payload.periodLabel);
            addRow(summarySheet, 3, null, "Generated Date", LocalDate.now().toString());
            addRow(summarySheet, 5, headerStyle, "Metric", "Value");
            addRow(summarySheet, 6, null, "Total Revenue (INR)", fmtDec(payload.summary.getTotalRevenue()));
            addRow(summarySheet, 7, null, "Total Cost (INR)", fmtDec(payload.summary.getTotalCost()));
            addRow(summarySheet, 8, null, "Total Profit (INR)", fmtDec(payload.summary.getTotalProfit()));
            addRow(summarySheet, 9, null, "Profit Margin (%)", fmtDec(payload.summary.getProfitMargin()));
            addRow(summarySheet, 10, null, "Total Orders", String.valueOf(payload.summary.getTotalOrders()));
            addRow(summarySheet, 11, null, "Total Units Sold", String.valueOf(payload.summary.getTotalUnitsSold()));
            addRow(summarySheet, 12, null, "Active Customers", String.valueOf(payload.summary.getTotalCustomers()));
            autoSize(summarySheet, 2);

            Sheet prodSheet = workbook.createSheet("Products");
            addRow(prodSheet, 0, headerStyle, "Product", "Category", "Units Sold", "Revenue (INR)", "Cost (INR)", "Profit (INR)");
            for (int i = 0; i < payload.products.size(); i++) {
                ProductPerformanceDTO p = payload.products.get(i);
                addRow(prodSheet, i + 1, null, p.getProductName(), nonBlank(p.getCategory(), "General"),
                        String.valueOf(p.getUnitsSold()), fmtDec(p.getTotalRevenue()),
                        fmtDec(p.getTotalCost()), fmtDec(p.getTotalProfit()));
            }
            autoSize(prodSheet, 6);

            Sheet regionSheet = workbook.createSheet("Regions");
            addRow(regionSheet, 0, headerStyle, "Region", "Orders", "Units Sold", "Revenue (INR)", "Profit (INR)");
            for (int i = 0; i < payload.regions.size(); i++) {
                RegionPerformanceDTO r = payload.regions.get(i);
                addRow(regionSheet, i + 1, null, nonBlank(r.getRegion(), "General"),
                        String.valueOf(r.getTotalOrders()), String.valueOf(r.getUnitsSold()),
                        fmtDec(r.getTotalRevenue()), fmtDec(r.getTotalProfit()));
            }
            autoSize(regionSheet, 5);

            Sheet custSheet = workbook.createSheet("Customers");
            addRow(custSheet, 0, headerStyle, "Customer", "Email", "Orders", "Units Purchased", "Total Revenue (INR)");
            for (int i = 0; i < payload.customers.size(); i++) {
                CustomerPerformanceDTO c = payload.customers.get(i);
                addRow(custSheet, i + 1, null, c.getCustomerName(), nonBlank(c.getEmail(), "-"),
                        String.valueOf(c.getTotalOrders()), String.valueOf(c.getTotalUnitsPurchased()),
                        fmtDec(c.getTotalRevenue()));
            }
            autoSize(custSheet, 5);

            Sheet txnSheet = workbook.createSheet("Transactions");
            addRow(txnSheet, 0, headerStyle, "Order ID", "Date", "Customer", "Product", "Quantity", "Unit Price (INR)", "Amount (INR)", "Region", "Status");
            for (int i = 0; i < payload.transactions.size(); i++) {
                SalesTransaction t = payload.transactions.get(i);
                BigDecimal amount = t.getUnitPrice().multiply(BigDecimal.valueOf(t.getQuantity()));
                addRow(txnSheet, i + 1, null, t.getExternalOrderId(), String.valueOf(t.getTransactionDate()),
                        nonBlank(t.getCustomerName(), "-"), nonBlank(t.getProductName(), "-"),
                        String.valueOf(t.getQuantity()), fmtDec(t.getUnitPrice()), fmtDec(amount),
                        nonBlank(t.getRegion(), "General"), nonBlank(t.getStatus(), "Completed"));
            }
            autoSize(txnSheet, 9);

            workbook.write(out);
            return out.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to generate Excel report", exception);
        }
    }

    private void addRow(Sheet sheet, int rowIndex, CellStyle style, String... values) {
        Row row = sheet.createRow(rowIndex);
        for (int i = 0; i < values.length; i++) {
            Cell cell = row.createCell(i);
            cell.setCellValue(values[i] != null ? values[i] : "");
            if (style != null) {
                cell.setCellStyle(style);
            }
        }
    }

    private void autoSize(Sheet sheet, int columns) {
        for (int i = 0; i < columns; i++) {
            sheet.autoSizeColumn(i);
        }
    }

    private byte[] exportPdf(ReportPayload payload) {
        List<PdfLine> lines = new ArrayList<>();
        lines.add(new PdfLine(true, 15, "RevenueLens - " + formatReportTitle(payload.reportType)));
        lines.add(new PdfLine(false, 10, "Business: " + sanitizeAscii(payload.businessName) + " | Period: " + payload.periodLabel));
        lines.add(new PdfLine(false, 9, "Generated: " + LocalDate.now()));
        lines.add(new PdfLine(false, 9, "----------------------------------------------------------------------------------------"));
        lines.add(new PdfLine(true, 11, "Financial Summary"));
        lines.add(new PdfLine(false, 10, String.format(Locale.US,
                "Total Revenue: INR %s   |   Total Profit: INR %s   |   Margin: %s%%",
                fmtDec(payload.summary.getTotalRevenue()),
                fmtDec(payload.summary.getTotalProfit()),
                fmtDec(payload.summary.getProfitMargin()))));
        lines.add(new PdfLine(false, 10, String.format(Locale.US,
                "Total Orders: %d   |   Units Sold: %d   |   Active Customers: %d",
                payload.summary.getTotalOrders(),
                payload.summary.getTotalUnitsSold(),
                payload.summary.getTotalCustomers())));
        lines.add(new PdfLine(false, 9, ""));

        lines.add(new PdfLine(true, 11, "Product Performance"));
        if (payload.products.isEmpty()) {
            lines.add(new PdfLine(false, 9, "No product sales recorded for this period."));
        } else {
            lines.add(new PdfLine(true, 9, "Product                          | Category     | Units | Revenue (INR)  | Profit (INR)"));
            for (ProductPerformanceDTO p : payload.products) {
                lines.add(new PdfLine(false, 9, String.format(Locale.US, "%-32s | %-12s | %5d | %14s | %12s",
                        truncate(sanitizeAscii(p.getProductName()), 32),
                        truncate(sanitizeAscii(nonBlank(p.getCategory(), "General")), 12),
                        p.getUnitsSold(),
                        fmtDec(p.getTotalRevenue()),
                        fmtDec(p.getTotalProfit()))));
            }
        }
        lines.add(new PdfLine(false, 9, ""));

        lines.add(new PdfLine(true, 11, "Regional Performance"));
        if (payload.regions.isEmpty()) {
            lines.add(new PdfLine(false, 9, "No regional data recorded for this period."));
        } else {
            lines.add(new PdfLine(true, 9, "Region                   | Orders | Units | Revenue (INR)  | Profit (INR)"));
            for (RegionPerformanceDTO r : payload.regions) {
                lines.add(new PdfLine(false, 9, String.format(Locale.US, "%-24s | %6d | %5d | %14s | %12s",
                        truncate(sanitizeAscii(nonBlank(r.getRegion(), "General")), 24),
                        r.getTotalOrders(),
                        r.getUnitsSold(),
                        fmtDec(r.getTotalRevenue()),
                        fmtDec(r.getTotalProfit()))));
            }
        }
        lines.add(new PdfLine(false, 9, ""));

        lines.add(new PdfLine(true, 11, "Customer Performance"));
        if (payload.customers.isEmpty()) {
            lines.add(new PdfLine(false, 9, "No customer sales recorded for this period."));
        } else {
            lines.add(new PdfLine(true, 9, "Customer                         | Orders | Units | Total Revenue (INR)"));
            for (CustomerPerformanceDTO c : payload.customers) {
                lines.add(new PdfLine(false, 9, String.format(Locale.US, "%-32s | %6d | %5d | %18s",
                        truncate(sanitizeAscii(c.getCustomerName()), 32),
                        c.getTotalOrders(),
                        c.getTotalUnitsPurchased(),
                        fmtDec(c.getTotalRevenue()))));
            }
        }
        lines.add(new PdfLine(false, 9, ""));

        if ("sales-performance".equals(payload.reportType) || "revenue-summary".equals(payload.reportType)) {
            lines.add(new PdfLine(true, 11, "Recent Sales Transactions (" + payload.transactions.size() + " records)"));
            if (payload.transactions.isEmpty()) {
                lines.add(new PdfLine(false, 9, "No sales transactions recorded for this period."));
            } else {
                lines.add(new PdfLine(true, 9, "Order ID     | Date       | Customer           | Product            | Amount (INR) | Status"));
                for (SalesTransaction t : payload.transactions) {
                    BigDecimal amount = t.getUnitPrice().multiply(BigDecimal.valueOf(t.getQuantity()));
                    lines.add(new PdfLine(false, 9, String.format(Locale.US, "%-12s | %-10s | %-18s | %-18s | %12s | %s",
                            truncate(sanitizeAscii(t.getExternalOrderId()), 12),
                            t.getTransactionDate(),
                            truncate(sanitizeAscii(nonBlank(t.getCustomerName(), "-")), 18),
                            truncate(sanitizeAscii(nonBlank(t.getProductName(), "-")), 18),
                            fmtDec(amount),
                            sanitizeAscii(nonBlank(t.getStatus(), "Completed")))));
                }
            }
        }

        return renderSimplePdf(lines);
    }

    private byte[] renderSimplePdf(List<PdfLine> lines) {
        int linesPerPage = 46;
        List<List<PdfLine>> pages = new ArrayList<>();
        for (int i = 0; i < lines.size(); i += linesPerPage) {
            pages.add(lines.subList(i, Math.min(i + linesPerPage, lines.size())));
        }
        if (pages.isEmpty()) {
            pages.add(List.of(new PdfLine(true, 12, "RevenueLens Report")));
        }

        // Objects:
        // 1: Catalog, 2: Pages, 3: Regular Font (Courier for crisp aligned tables), 4: Bold Font (Courier-Bold)
        // Then per page: Page obj + Content stream obj
        List<String> objects = new ArrayList<>();
        objects.add(""); // 1-indexed placeholder
        objects.add("<< /Type /Catalog /Pages 2 0 R >>");

        StringBuilder kids = new StringBuilder();
        int firstPageObjId = 5;
        for (int p = 0; p < pages.size(); p++) {
            int pageObjId = firstPageObjId + p * 2;
            kids.append(pageObjId).append(" 0 R ");
        }
        objects.add("<< /Type /Pages /Kids [ " + kids + "] /Count " + pages.size() + " >>");
        objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Courier >>");
        objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Courier-Bold >>");

        for (List<PdfLine> pageLines : pages) {
            int pageObjId = objects.size();
            int contentObjId = pageObjId + 1;
            objects.add("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Resources << /Font << /F1 3 0 R /F2 4 0 R >> >> /Contents " + contentObjId + " 0 R >>");

            StringBuilder stream = new StringBuilder();
            stream.append("BT\n");
            int y = 752;
            for (PdfLine line : pageLines) {
                String fontRef = line.bold ? "/F2" : "/F1";
                stream.append(fontRef).append(" ").append(line.fontSize).append(" Tf\n");
                stream.append("1 0 0 1 36 ").append(y).append(" Tm\n");
                stream.append("(").append(escapePdfText(line.text)).append(") Tj\n");
                y -= 15;
            }
            stream.append("ET\n");
            String streamStr = stream.toString();
            byte[] streamBytes = streamStr.getBytes(StandardCharsets.ISO_8859_1);
            objects.add("<< /Length " + streamBytes.length + " >>\nstream\n" + streamStr + "endstream");
        }

        ByteArrayOutputStream pdf = new ByteArrayOutputStream();
        List<Integer> offsets = new ArrayList<>();
        offsets.add(0);
        writeAscii(pdf, "%PDF-1.4\n");

        for (int id = 1; id < objects.size(); id++) {
            offsets.add(pdf.size());
            writeAscii(pdf, id + " 0 obj\n");
            writeAscii(pdf, objects.get(id));
            writeAscii(pdf, "\nendobj\n");
        }

        int xrefOffset = pdf.size();
        writeAscii(pdf, "xref\n0 " + objects.size() + "\n");
        writeAscii(pdf, "0000000000 65535 f \n");
        for (int id = 1; id < objects.size(); id++) {
            writeAscii(pdf, String.format(Locale.US, "%010d 00000 n \n", offsets.get(id)));
        }
        writeAscii(pdf, "trailer\n<< /Size " + objects.size() + " /Root 1 0 R >>\nstartxref\n" + xrefOffset + "\n%%EOF\n");
        return pdf.toByteArray();
    }

    private void writeAscii(ByteArrayOutputStream out, String text) {
        byte[] bytes = text.getBytes(StandardCharsets.ISO_8859_1);
        out.write(bytes, 0, bytes.length);
    }

    private String escapePdfText(String text) {
        return text.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)");
    }

    private String sanitizeAscii(String text) {
        if (text == null) return "";
        StringBuilder sb = new StringBuilder();
        for (char c : text.toCharArray()) {
            sb.append(c >= 32 && c <= 126 ? c : ' ');
        }
        return sb.toString();
    }

    private String truncate(String value, int max) {
        if (value == null) return "";
        return value.length() <= max ? value : value.substring(0, Math.max(0, max - 2)) + "..";
    }

    private String fmtDec(BigDecimal value) {
        if (value == null) return "0.00";
        return value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private String nonBlank(String value, String fallback) {
        return (value == null || value.isBlank()) ? fallback : value;
    }

    private String formatReportTitle(String reportType) {
        return switch (reportType) {
            case "sales-performance" -> "Sales Performance Report";
            case "product-performance" -> "Product Performance Report";
            case "customer-analysis" -> "Customer Analysis Report";
            default -> "Revenue Summary Report";
        };
    }

    public record GeneratedReport(byte[] bytes, String contentType, String fileName) {}

    private record PdfLine(boolean bold, int fontSize, String text) {}

    private record ReportPayload(
            String businessName,
            String reportType,
            String periodLabel,
            DashboardSummaryDTO summary,
            List<ProductPerformanceDTO> products,
            List<RegionPerformanceDTO> regions,
            List<CustomerPerformanceDTO> customers,
            List<SalesTransaction> transactions) {}
}
