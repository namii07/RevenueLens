package com.example.revenuelens.controller;

import com.example.revenuelens.dto.CopilotDTOs.BusinessPulseResponseDTO;
import com.example.revenuelens.dto.CustomerPerformanceDTO;
import com.example.revenuelens.dto.DashboardSummaryDTO;
import com.example.revenuelens.dto.ProductPerformanceDTO;
import com.example.revenuelens.dto.RegionPerformanceDTO;
import com.example.revenuelens.entity.Business;
import com.example.revenuelens.entity.Customer;
import com.example.revenuelens.entity.Product;
import com.example.revenuelens.entity.SalesTransaction;
import com.example.revenuelens.exception.InvalidRequestException;
import com.example.revenuelens.exception.ResourceNotFoundException;
import com.example.revenuelens.repository.BusinessRepository;
import com.example.revenuelens.repository.CustomerRepository;
import com.example.revenuelens.repository.ProductRepository;
import com.example.revenuelens.repository.SalesTransactionRepository;
import com.example.revenuelens.service.BusinessPulseService;
import com.example.revenuelens.service.ReportService;
import com.example.revenuelens.service.SalesAnalyticsService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.*;

@RestController
@RequestMapping("/api/internal/ai")
public class InternalAnalyticsController {

    private final BusinessRepository businessRepository;
    private final SalesAnalyticsService analyticsService;
    private final ProductRepository productRepository;
    private final CustomerRepository customerRepository;
    private final SalesTransactionRepository transactionRepository;
    private final BusinessPulseService businessPulseService;
    private final ReportService reportService;
    private final String serviceToken;

    @Autowired
    public InternalAnalyticsController(
            BusinessRepository businessRepository,
            SalesAnalyticsService analyticsService,
            ProductRepository productRepository,
            CustomerRepository customerRepository,
            SalesTransactionRepository transactionRepository,
            BusinessPulseService businessPulseService,
            ReportService reportService,
            @Value("${rag.service.token:}") String serviceToken) {
        this.businessRepository = businessRepository;
        this.analyticsService = analyticsService;
        this.productRepository = productRepository;
        this.customerRepository = customerRepository;
        this.transactionRepository = transactionRepository;
        this.businessPulseService = businessPulseService;
        this.reportService = reportService;
        this.serviceToken = serviceToken != null ? serviceToken : "";
    }

    public InternalAnalyticsController(
            BusinessRepository businessRepository,
            SalesAnalyticsService analyticsService,
            ProductRepository productRepository,
            CustomerRepository customerRepository,
            SalesTransactionRepository transactionRepository,
            String serviceToken) {
        this(businessRepository, analyticsService, productRepository, customerRepository,
                transactionRepository, null, null, serviceToken);
    }

    private record VerifiedScope(Business business, String ownerEmail) {}

    private VerifiedScope verifyAndResolveScope(
            String providedToken,
            String rawUserId,
            String rawBusinessId) {

        if (serviceToken.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "RAG service token is not configured");
        }
        if (providedToken == null || !MessageDigest.isEqual(
                providedToken.getBytes(StandardCharsets.UTF_8),
                serviceToken.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid internal service token");
        }
        if (rawUserId == null || rawUserId.isBlank() || rawBusinessId == null || rawBusinessId.isBlank()) {
            throw new InvalidRequestException("Authenticated user ID and business ID headers are required");
        }

        Long userId;
        Long businessId;
        try {
            userId = Long.valueOf(rawUserId.trim());
            businessId = Long.valueOf(rawBusinessId.trim());
        } catch (NumberFormatException ex) {
            throw new InvalidRequestException("Invalid user ID or business ID header");
        }

        Business business = businessRepository.findByIdAndOwnerId(businessId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Business not found or access denied for user"));

        return new VerifiedScope(business, business.getOwner().getEmail());
    }

    private void validateDatePair(LocalDate startDate, LocalDate endDate) {
        if ((startDate == null) != (endDate == null)) {
            throw new InvalidRequestException("Both startDate and endDate must be provided together");
        }
        if (startDate != null && startDate.isAfter(endDate)) {
            throw new InvalidRequestException("startDate cannot be after endDate");
        }
    }

    private List<SalesTransaction> loadTransactions(Long businessId, LocalDate startDate, LocalDate endDate) {
        validateDatePair(startDate, endDate);
        return (startDate != null && endDate != null)
                ? transactionRepository.findByBusinessIdAndTransactionDateBetweenOrderByTransactionDateDescIdDesc(
                        businessId, startDate, endDate)
                : transactionRepository.findByBusinessIdOrderByTransactionDateDescIdDesc(businessId);
    }

    private boolean isCancelled(SalesTransaction t) {
        return t.getStatus() != null && "cancelled".equalsIgnoreCase(t.getStatus().trim());
    }

    @GetMapping("/revenue-summary")
    public Map<String, Object> getRevenueSummary(
            @RequestHeader(value = "X-Revenuelens-Service-Token", required = false) String token,
            @RequestHeader(value = "X-Revenuelens-User-Id", required = false) String userId,
            @RequestHeader(value = "X-Revenuelens-Business-Id", required = false) String businessId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {

        VerifiedScope scope = verifyAndResolveScope(token, userId, businessId);
        validateDatePair(startDate, endDate);
        Long bizId = scope.business().getId();

        DashboardSummaryDTO summary = (startDate != null)
                ? analyticsService.getDashboardSummaryByDateRange(bizId, startDate, endDate, scope.ownerEmail())
                : analyticsService.getDashboardSummary(bizId, scope.ownerEmail());
        Map<String, Object> insights = analyticsService.getBusinessInsights(bizId, startDate, endDate, scope.ownerEmail());

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("businessName", scope.business().getName());
        result.put("period", startDate != null ? (startDate + " to " + endDate) : "All Time");
        result.put("summary", summary);
        result.put("momRevenueGrowthPercent", insights.get("momRevenueGrowthPercent"));
        result.put("qoqRevenueGrowthPercent", insights.get("qoqRevenueGrowthPercent"));
        result.put("currentMonthRevenue", insights.get("currentMonthRevenue"));
        result.put("previousMonthRevenue", insights.get("previousMonthRevenue"));
        result.put("currentQuarterRevenue", insights.get("currentQuarterRevenue"));
        result.put("previousQuarterRevenue", insights.get("previousQuarterRevenue"));
        return result;
    }

    @GetMapping("/monthly-trends")
    public Map<String, Object> getMonthlyTrends(
            @RequestHeader(value = "X-Revenuelens-Service-Token", required = false) String token,
            @RequestHeader(value = "X-Revenuelens-User-Id", required = false) String userId,
            @RequestHeader(value = "X-Revenuelens-Business-Id", required = false) String businessId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {

        VerifiedScope scope = verifyAndResolveScope(token, userId, businessId);
        List<SalesTransaction> txns = loadTransactions(scope.business().getId(), startDate, endDate);

        record MonthAcc(Set<String> orders, long units, BigDecimal rev, BigDecimal cost) {}
        Map<String, MonthAcc> monthly = new TreeMap<>();
        for (SalesTransaction t : txns) {
            if (isCancelled(t) || t.getTransactionDate() == null) continue;
            String ym = t.getTransactionDate().toString().substring(0, 7);
            long qty = t.getQuantity() != null ? t.getQuantity() : 0;
            BigDecimal rev = BigDecimal.valueOf(qty).multiply(t.getUnitPrice());
            BigDecimal cost = BigDecimal.valueOf(qty).multiply(t.getUnitCost());
            MonthAcc acc = monthly.computeIfAbsent(ym, k -> new MonthAcc(new LinkedHashSet<>(), 0L, BigDecimal.ZERO, BigDecimal.ZERO));
            acc.orders.add(t.getExternalOrderId());
            monthly.put(ym, new MonthAcc(acc.orders, acc.units + qty, acc.rev.add(rev), acc.cost.add(cost)));
        }

        List<Map<String, Object>> series = new ArrayList<>();
        for (Map.Entry<String, MonthAcc> entry : monthly.entrySet()) {
            MonthAcc acc = entry.getValue();
            BigDecimal profit = acc.rev.subtract(acc.cost);
            BigDecimal margin = acc.rev.compareTo(BigDecimal.ZERO) > 0
                    ? profit.multiply(BigDecimal.valueOf(100)).divide(acc.rev, 2, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("month", entry.getKey());
            row.put("revenue", acc.rev);
            row.put("cost", acc.cost);
            row.put("profit", profit);
            row.put("profitMarginPercent", margin);
            row.put("orders", acc.orders.size());
            row.put("unitsSold", acc.units);
            series.add(row);
        }

        return Map.of(
                "businessName", scope.business().getName(),
                "months", series
        );
    }

    @GetMapping("/period-comparison")
    public Map<String, Object> comparePeriods(
            @RequestHeader(value = "X-Revenuelens-Service-Token", required = false) String token,
            @RequestHeader(value = "X-Revenuelens-User-Id", required = false) String userId,
            @RequestHeader(value = "X-Revenuelens-Business-Id", required = false) String businessId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDateA,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDateA,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDateB,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDateB) {

        VerifiedScope scope = verifyAndResolveScope(token, userId, businessId);
        Long bizId = scope.business().getId();

        DashboardSummaryDTO periodA = analyticsService.getDashboardSummaryByDateRange(bizId, startDateA, endDateA, scope.ownerEmail());
        DashboardSummaryDTO periodB = analyticsService.getDashboardSummaryByDateRange(bizId, startDateB, endDateB, scope.ownerEmail());

        BigDecimal revDelta = periodB.getTotalRevenue().subtract(periodA.getTotalRevenue());
        BigDecimal growthPct = periodA.getTotalRevenue().compareTo(BigDecimal.ZERO) > 0
                ? revDelta.multiply(BigDecimal.valueOf(100)).divide(periodA.getTotalRevenue(), 2, RoundingMode.HALF_UP)
                : null;

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("periodA", Map.of("range", startDateA + " to " + endDateA, "summary", periodA));
        result.put("periodB", Map.of("range", startDateB + " to " + endDateB, "summary", periodB));
        result.put("revenueDelta", revDelta);
        result.put("revenueGrowthPercent", growthPct);
        result.put("profitDelta", periodB.getTotalProfit().subtract(periodA.getTotalProfit()));
        return result;
    }

    @GetMapping("/transaction-status-summary")
    public Map<String, Object> getTransactionStatusSummary(
            @RequestHeader(value = "X-Revenuelens-Service-Token", required = false) String token,
            @RequestHeader(value = "X-Revenuelens-User-Id", required = false) String userId,
            @RequestHeader(value = "X-Revenuelens-Business-Id", required = false) String businessId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {

        VerifiedScope scope = verifyAndResolveScope(token, userId, businessId);
        List<SalesTransaction> txns = loadTransactions(scope.business().getId(), startDate, endDate);

        record StatusAcc(long count, long units, BigDecimal amount, BigDecimal cost) {}
        Map<String, StatusAcc> grouped = new LinkedHashMap<>();
        for (SalesTransaction t : txns) {
            String status = (t.getStatus() == null || t.getStatus().isBlank()) ? "Completed" : t.getStatus().trim();
            long qty = t.getQuantity() != null ? t.getQuantity() : 0;
            BigDecimal amount = BigDecimal.valueOf(qty).multiply(t.getUnitPrice());
            BigDecimal cost = BigDecimal.valueOf(qty).multiply(t.getUnitCost());
            StatusAcc prev = grouped.getOrDefault(status, new StatusAcc(0L, 0L, BigDecimal.ZERO, BigDecimal.ZERO));
            grouped.put(status, new StatusAcc(prev.count + 1, prev.units + qty, prev.amount.add(amount), prev.cost.add(cost)));
        }

        List<Map<String, Object>> breakdown = new ArrayList<>();
        for (Map.Entry<String, StatusAcc> entry : grouped.entrySet()) {
            StatusAcc acc = entry.getValue();
            breakdown.add(Map.of(
                    "status", entry.getKey(),
                    "transactionCount", acc.count,
                    "units", acc.units,
                    "grossAmount", acc.amount,
                    "grossCost", acc.cost,
                    "includedInAnalyticsRevenue", !"cancelled".equalsIgnoreCase(entry.getKey())
            ));
        }

        return Map.of(
                "businessName", scope.business().getName(),
                "totalTransactions", txns.size(),
                "breakdown", breakdown
        );
    }

    @GetMapping("/product-performance")
    public Map<String, Object> getProductIntelligence(
            @RequestHeader(value = "X-Revenuelens-Service-Token", required = false) String token,
            @RequestHeader(value = "X-Revenuelens-User-Id", required = false) String userId,
            @RequestHeader(value = "X-Revenuelens-Business-Id", required = false) String businessId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(defaultValue = "15") int lowStockThreshold) {

        VerifiedScope scope = verifyAndResolveScope(token, userId, businessId);
        validateDatePair(startDate, endDate);
        Long bizId = scope.business().getId();

        List<ProductPerformanceDTO> products = (startDate != null)
                ? analyticsService.getProductPerformanceByDateRange(bizId, startDate, endDate, scope.ownerEmail())
                : analyticsService.getProductPerformance(bizId, scope.ownerEmail());
        List<Map<String, Object>> categories = (startDate != null)
                ? analyticsService.getCategoryPerformanceByDateRange(bizId, startDate, endDate, scope.ownerEmail())
                : analyticsService.getCategoryPerformance(bizId, scope.ownerEmail());

        List<Product> catalog = productRepository.findByBusinessId(bizId);
        List<Map<String, Object>> lowStock = catalog.stream()
                .filter(p -> (p.getStock() != null ? p.getStock() : 0) <= lowStockThreshold)
                .map(p -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", p.getId());
                    m.put("name", p.getName());
                    m.put("sku", p.getSku());
                    m.put("category", p.getCategory());
                    m.put("stock", p.getStock() != null ? p.getStock() : 0);
                    m.put("unitPrice", p.getPrice());
                    return m;
                })
                .toList();

        return Map.of(
                "businessName", scope.business().getName(),
                "productPerformance", products,
                "categoryPerformance", categories,
                "lowStockThreshold", lowStockThreshold,
                "lowStockProducts", lowStock,
                "totalCatalogProducts", catalog.size()
        );
    }

    @GetMapping("/product-trends")
    public Map<String, Object> getProductSalesTrends(
            @RequestHeader(value = "X-Revenuelens-Service-Token", required = false) String token,
            @RequestHeader(value = "X-Revenuelens-User-Id", required = false) String userId,
            @RequestHeader(value = "X-Revenuelens-Business-Id", required = false) String businessId,
            @RequestParam(required = false) String productName,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {

        VerifiedScope scope = verifyAndResolveScope(token, userId, businessId);
        List<SalesTransaction> txns = loadTransactions(scope.business().getId(), startDate, endDate);
        String filterName = (productName != null && !productName.isBlank()) ? productName.trim() : null;

        record ProdTrendKey(String month, String product) implements Comparable<ProdTrendKey> {
            @Override
            public int compareTo(ProdTrendKey o) {
                int c = this.month.compareTo(o.month);
                return c != 0 ? c : this.product.compareToIgnoreCase(o.product);
            }
        }
        record TrendAcc(long units, BigDecimal rev, BigDecimal profit) {}

        Map<ProdTrendKey, TrendAcc> map = new TreeMap<>();
        for (SalesTransaction t : txns) {
            if (isCancelled(t) || t.getTransactionDate() == null) continue;
            String pName = (t.getProduct() != null && t.getProduct().getName() != null)
                    ? t.getProduct().getName()
                    : (t.getProductName() != null ? t.getProductName() : "Unassigned Product");
            if (filterName != null && !pName.toLowerCase(Locale.ROOT).contains(filterName.toLowerCase(Locale.ROOT))) {
                continue;
            }
            String ym = t.getTransactionDate().toString().substring(0, 7);
            long qty = t.getQuantity() != null ? t.getQuantity() : 0;
            BigDecimal rev = BigDecimal.valueOf(qty).multiply(t.getUnitPrice());
            BigDecimal cost = BigDecimal.valueOf(qty).multiply(t.getUnitCost());
            ProdTrendKey key = new ProdTrendKey(ym, pName);
            TrendAcc prev = map.getOrDefault(key, new TrendAcc(0L, BigDecimal.ZERO, BigDecimal.ZERO));
            map.put(key, new TrendAcc(prev.units + qty, prev.rev.add(rev), prev.profit.add(rev.subtract(cost))));
        }

        List<Map<String, Object>> trends = new ArrayList<>();
        for (Map.Entry<ProdTrendKey, TrendAcc> entry : map.entrySet()) {
            trends.add(Map.of(
                    "month", entry.getKey().month,
                    "productName", entry.getKey().product,
                    "unitsSold", entry.getValue().units,
                    "revenue", entry.getValue().rev,
                    "profit", entry.getValue().profit
            ));
        }
        return Map.of("businessName", scope.business().getName(), "trends", trends);
    }

    @GetMapping("/customer-intelligence")
    public Map<String, Object> getCustomerIntelligence(
            @RequestHeader(value = "X-Revenuelens-Service-Token", required = false) String token,
            @RequestHeader(value = "X-Revenuelens-User-Id", required = false) String userId,
            @RequestHeader(value = "X-Revenuelens-Business-Id", required = false) String businessId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {

        VerifiedScope scope = verifyAndResolveScope(token, userId, businessId);
        validateDatePair(startDate, endDate);
        Long bizId = scope.business().getId();

        List<CustomerPerformanceDTO> customers = (startDate != null)
                ? analyticsService.getCustomerPerformanceByDateRange(bizId, startDate, endDate, scope.ownerEmail())
                : analyticsService.getCustomerPerformance(bizId, scope.ownerEmail());
        Map<String, Object> insights = analyticsService.getBusinessInsights(bizId, startDate, endDate, scope.ownerEmail());
        List<Customer> directory = customerRepository.findByBusinessId(bizId);

        return Map.of(
                "businessName", scope.business().getName(),
                "topCustomers", customers,
                "registeredCustomerCount", directory.size(),
                "customerSegments", insights.get("customerSegments"),
                "returningCustomers", insights.get("returningCustomers"),
                "returningCustomerPercentage", insights.get("returningCustomerPercentage"),
                "customerLifetimeValue", insights.get("customerLifetimeValue")
        );
    }

    @GetMapping("/customer-history")
    public Map<String, Object> getCustomerPurchaseHistory(
            @RequestHeader(value = "X-Revenuelens-Service-Token", required = false) String token,
            @RequestHeader(value = "X-Revenuelens-User-Id", required = false) String userId,
            @RequestHeader(value = "X-Revenuelens-Business-Id", required = false) String businessId,
            @RequestParam(required = false) String customerName,
            @RequestParam(defaultValue = "25") int limit) {

        VerifiedScope scope = verifyAndResolveScope(token, userId, businessId);
        Long bizId = scope.business().getId();
        List<SalesTransaction> txns = transactionRepository.findByBusinessIdOrderByTransactionDateDescIdDesc(bizId);
        String needle = (customerName != null && !customerName.isBlank())
                ? customerName.trim().toLowerCase(Locale.ROOT) : null;

        int cap = Math.max(1, Math.min(limit, 50));
        List<Map<String, Object>> history = txns.stream()
                .filter(t -> {
                    if (needle == null) return true;
                    String cName = (t.getCustomer() != null && t.getCustomer().getName() != null)
                            ? t.getCustomer().getName() : (t.getCustomerName() != null ? t.getCustomerName() : "");
                    return cName.toLowerCase(Locale.ROOT).contains(needle);
                })
                .limit(cap)
                .map(t -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("orderId", t.getExternalOrderId());
                    row.put("date", t.getTransactionDate());
                    row.put("customerName", t.getCustomer() != null ? t.getCustomer().getName() : t.getCustomerName());
                    row.put("productName", t.getProduct() != null ? t.getProduct().getName() : t.getProductName());
                    row.put("quantity", t.getQuantity());
                    row.put("amount", BigDecimal.valueOf(t.getQuantity()).multiply(t.getUnitPrice()));
                    row.put("status", t.getStatus());
                    row.put("region", t.getRegion());
                    return row;
                })
                .toList();

        return Map.of("businessName", scope.business().getName(), "transactions", history);
    }

    @GetMapping("/regional-performance")
    public Map<String, Object> getRegionalIntelligence(
            @RequestHeader(value = "X-Revenuelens-Service-Token", required = false) String token,
            @RequestHeader(value = "X-Revenuelens-User-Id", required = false) String userId,
            @RequestHeader(value = "X-Revenuelens-Business-Id", required = false) String businessId,
            @RequestParam(required = false) String region,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {

        VerifiedScope scope = verifyAndResolveScope(token, userId, businessId);
        validateDatePair(startDate, endDate);
        Long bizId = scope.business().getId();

        List<RegionPerformanceDTO> regions = (startDate != null)
                ? analyticsService.getRegionPerformanceByDateRange(bizId, startDate, endDate, scope.ownerEmail())
                : analyticsService.getRegionPerformance(bizId, scope.ownerEmail());

        String regionFilter = (region != null && !region.isBlank()) ? region.trim().toLowerCase(Locale.ROOT) : null;
        List<SalesTransaction> txns = loadTransactions(bizId, startDate, endDate);

        record RegTrendKey(String month, String reg) implements Comparable<RegTrendKey> {
            @Override
            public int compareTo(RegTrendKey o) {
                int c = this.month.compareTo(o.month);
                return c != 0 ? c : this.reg.compareToIgnoreCase(o.reg);
            }
        }
        record RegAcc(Set<String> orders, long units, BigDecimal rev, BigDecimal profit) {}
        Map<RegTrendKey, RegAcc> trendMap = new TreeMap<>();

        for (SalesTransaction t : txns) {
            if (isCancelled(t) || t.getTransactionDate() == null) continue;
            String reg = (t.getRegion() == null || t.getRegion().isBlank()) ? "General" : t.getRegion().trim();
            if (regionFilter != null && !reg.toLowerCase(Locale.ROOT).contains(regionFilter)) continue;

            String ym = t.getTransactionDate().toString().substring(0, 7);
            long qty = t.getQuantity() != null ? t.getQuantity() : 0;
            BigDecimal rev = BigDecimal.valueOf(qty).multiply(t.getUnitPrice());
            BigDecimal cost = BigDecimal.valueOf(qty).multiply(t.getUnitCost());
            RegTrendKey key = new RegTrendKey(ym, reg);
            RegAcc prev = trendMap.computeIfAbsent(key, k -> new RegAcc(new LinkedHashSet<>(), 0L, BigDecimal.ZERO, BigDecimal.ZERO));
            prev.orders.add(t.getExternalOrderId());
            trendMap.put(key, new RegAcc(prev.orders, prev.units + qty, prev.rev.add(rev), prev.profit.add(rev.subtract(cost))));
        }

        List<Map<String, Object>> trends = new ArrayList<>();
        for (Map.Entry<RegTrendKey, RegAcc> entry : trendMap.entrySet()) {
            trends.add(Map.of(
                    "month", entry.getKey().month,
                    "region", entry.getKey().reg,
                    "orders", entry.getValue().orders.size(),
                    "unitsSold", entry.getValue().units,
                    "revenue", entry.getValue().rev,
                    "profit", entry.getValue().profit
            ));
        }

        return Map.of(
                "businessName", scope.business().getName(),
                "regions", regions,
                "regionalTrends", trends
        );
    }

    @GetMapping("/business-pulse")
    public Map<String, Object> getBusinessPulseAndAnomalies(
            @RequestHeader(value = "X-Revenuelens-Service-Token", required = false) String token,
            @RequestHeader(value = "X-Revenuelens-User-Id", required = false) String userId,
            @RequestHeader(value = "X-Revenuelens-Business-Id", required = false) String businessId,
            @RequestParam(required = false) String currentPage) {

        VerifiedScope scope = verifyAndResolveScope(token, userId, businessId);
        BusinessPulseResponseDTO pulse = businessPulseService.computePulseForBusiness(scope.business(), currentPage);

        return Map.of(
                "businessId", scope.business().getId(),
                "businessName", scope.business().getName(),
                "sufficientData", pulse.sufficientData(),
                "statusMessage", pulse.statusMessage(),
                "insights", pulse.insights()
        );
    }

    @PostMapping("/prepare-report")
    public Map<String, Object> prepareAuthorizedReport(
            @RequestHeader(value = "X-Revenuelens-Service-Token", required = false) String token,
            @RequestHeader(value = "X-Revenuelens-User-Id", required = false) String userId,
            @RequestHeader(value = "X-Revenuelens-Business-Id", required = false) String businessId,
            @RequestBody(required = false) Map<String, Object> body) {

        VerifiedScope scope = verifyAndResolveScope(token, userId, businessId);
        String reportType = body != null && body.get("reportType") != null
                ? String.valueOf(body.get("reportType")) : "revenue-summary";
        String format = body != null && body.get("format") != null
                ? String.valueOf(body.get("format")) : "pdf";
        LocalDate startDate = parseOptionalDate(body != null ? body.get("startDate") : null);
        LocalDate endDate = parseOptionalDate(body != null ? body.get("endDate") : null);
        String category = body != null && body.get("category") != null ? String.valueOf(body.get("category")) : null;
        String product = body != null && body.get("product") != null ? String.valueOf(body.get("product")) : null;
        String region = body != null && body.get("region") != null ? String.valueOf(body.get("region")) : null;

        ReportService.GeneratedReport generated = reportService.generateReport(
                scope.business().getId(),
                reportType,
                format,
                startDate,
                endDate,
                category,
                product,
                region,
                scope.ownerEmail()
        );

        Map<String, Object> queryParams = new LinkedHashMap<>();
        queryParams.put("businessId", scope.business().getId());
        queryParams.put("reportType", reportType);
        queryParams.put("format", format);
        if (startDate != null) queryParams.put("startDate", startDate.toString());
        if (endDate != null) queryParams.put("endDate", endDate.toString());
        if (category != null && !category.isBlank()) queryParams.put("category", category);
        if (product != null && !product.isBlank()) queryParams.put("product", product);
        if (region != null && !region.isBlank()) queryParams.put("region", region);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("ready", true);
        result.put("requiresConfirmation", false);
        result.put("businessId", scope.business().getId());
        result.put("businessName", scope.business().getName());
        result.put("reportType", reportType);
        result.put("format", format.toLowerCase(Locale.ROOT));
        result.put("fileName", generated.fileName());
        result.put("contentType", generated.contentType());
        result.put("sizeBytes", generated.bytes().length);
        result.put("downloadEndpoint", "/api/reports/export");
        result.put("queryParams", queryParams);
        return result;
    }

    private LocalDate parseOptionalDate(Object raw) {
        if (raw == null) return null;
        String text = String.valueOf(raw).trim();
        if (text.isEmpty() || "null".equalsIgnoreCase(text)) return null;
        try {
            return LocalDate.parse(text);
        } catch (Exception ex) {
            throw new InvalidRequestException("Invalid ISO date parameter: " + text);
        }
    }
}
