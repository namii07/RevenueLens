
package com.example.revenuelens.service;

import com.example.revenuelens.dto.DashboardSummaryDTO;
import com.example.revenuelens.dto.RevenueTrendDTO;
import com.example.revenuelens.dto.ProductPerformanceDTO;
import com.example.revenuelens.dto.RegionPerformanceDTO;
import com.example.revenuelens.dto.CustomerPerformanceDTO;

import com.example.revenuelens.entity.Customer;
import com.example.revenuelens.repository.BusinessRepository;
import com.example.revenuelens.repository.CustomerRepository;
import com.example.revenuelens.repository.ProductRepository;
import com.example.revenuelens.repository.SalesAnalyticsRepository;

import com.example.revenuelens.exception.ResourceNotFoundException;
import com.example.revenuelens.exception.InvalidRequestException;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.IsoFields;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class SalesAnalyticsService {

    private final SalesAnalyticsRepository analyticsRepository;
    private final BusinessRepository businessRepository;
    private final ProductRepository productRepository;
    private final CustomerRepository customerRepository;

    public SalesAnalyticsService(
            SalesAnalyticsRepository analyticsRepository,
            BusinessRepository businessRepository,
            ProductRepository productRepository,
            CustomerRepository customerRepository) {

        this.analyticsRepository = analyticsRepository;
        this.businessRepository = businessRepository;
        this.productRepository = productRepository;
        this.customerRepository = customerRepository;
    }

    // Dashboard summary - all dates
    public DashboardSummaryDTO getDashboardSummary(
            Long businessId, String email) {

        verifyBusinessOwnership(businessId, email);

        Object[] result =
                analyticsRepository.getDashboardSummary(businessId);

        return convertDashboardSummary(businessId, result);
    }

    // Dashboard summary - selected date range
    public DashboardSummaryDTO getDashboardSummaryByDateRange(
            Long businessId,
            LocalDate startDate,
            LocalDate endDate,
            String email) {

        verifyBusinessOwnership(businessId, email);
        validateDateRange(startDate, endDate);

        Object[] result =
                analyticsRepository.getDashboardSummaryByDateRange(
                        businessId, startDate, endDate);

        return convertDashboardSummary(businessId, result);
    }

    // Convert dashboard query results into DTO
    private DashboardSummaryDTO convertDashboardSummary(
            Long businessId,
            Object[] result) {

        if (result != null && result.length == 1 && result[0] instanceof Object[] nested) {
            result = nested;
        }
        BigDecimal totalRevenue = toBigDecimal(result[0]);
        BigDecimal totalCost = toBigDecimal(result[1]);

        Long totalOrders = ((Number) result[2]).longValue();
        Long totalUnitsSold = ((Number) result[3]).longValue();
        Long totalCustomers = result.length > 4 && result[4] != null
                ? ((Number) result[4]).longValue() : 0L;
        long totalProducts = productRepository.countByBusinessId(businessId);

        BigDecimal totalProfit =
                totalRevenue.subtract(totalCost);

        BigDecimal profitMargin = BigDecimal.ZERO;

        if (totalRevenue.compareTo(BigDecimal.ZERO) > 0) {
            profitMargin = totalProfit
                    .multiply(BigDecimal.valueOf(100))
                    .divide(totalRevenue, 2, RoundingMode.HALF_UP);
        }

        BigDecimal averageOrderValue = totalOrders > 0
                ? totalRevenue.divide(BigDecimal.valueOf(totalOrders), 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        return new DashboardSummaryDTO(
                totalRevenue,
                totalCost,
                totalProfit,
                profitMargin,
                totalOrders,
                totalUnitsSold,
                totalCustomers,
                totalProducts,
                averageOrderValue
        );
    }

    // Revenue trend
    public List<RevenueTrendDTO> getRevenueTrend(
            Long businessId,
            LocalDate startDate,
            LocalDate endDate,
            String email) {

        verifyBusinessOwnership(businessId, email);
        validateDateRange(startDate, endDate);

        List<Object[]> results =
                analyticsRepository.getRevenueTrend(
                        businessId, startDate, endDate);

        List<RevenueTrendDTO> trend = new ArrayList<>();

        for (Object[] row : results) {

            LocalDate date = (LocalDate) row[0];

            BigDecimal revenue = toBigDecimal(row[1]);
            BigDecimal cost = toBigDecimal(row[2]);
            Long orders = row.length > 3 && row[3] != null ? ((Number) row[3]).longValue() : 0L;
            Long unitsSold = row.length > 4 && row[4] != null ? ((Number) row[4]).longValue() : 0L;

            trend.add(new RevenueTrendDTO(
                    date,
                    revenue,
                    cost,
                    revenue.subtract(cost),
                    orders,
                    unitsSold
            ));
        }

        return trend;
    }

    // Product performance - all dates
    public List<ProductPerformanceDTO> getProductPerformance(
            Long businessId, String email) {

        verifyBusinessOwnership(businessId, email);

        List<Object[]> results =
                analyticsRepository.getProductPerformance(businessId);

        return convertProductResults(results);
    }

    // Product performance - selected date range
    public List<ProductPerformanceDTO> getProductPerformanceByDateRange(
            Long businessId,
            LocalDate startDate,
            LocalDate endDate,
            String email) {

        verifyBusinessOwnership(businessId, email);
        validateDateRange(startDate, endDate);

        List<Object[]> results =
                analyticsRepository.getProductPerformanceByDateRange(
                        businessId, startDate, endDate);

        return convertProductResults(results);
    }

    // Convert product query results into DTOs
    private List<ProductPerformanceDTO> convertProductResults(
            List<Object[]> results) {

        List<ProductPerformanceDTO> products = new ArrayList<>();

        for (Object[] row : results) {

            Long productId = row[0] != null ? ((Number) row[0]).longValue() : null;
            String productName = (String) row[1];
            String category = (String) row[2];
            Long unitsSold = ((Number) row[3]).longValue();

            BigDecimal revenue = toBigDecimal(row[4]);
            BigDecimal cost = toBigDecimal(row[5]);

            products.add(new ProductPerformanceDTO(
                    productId,
                    productName,
                    category,
                    unitsSold,
                    revenue,
                    cost,
                    revenue.subtract(cost)
            ));
        }

        return products;
    }

    // Regional performance - all dates
    public List<RegionPerformanceDTO> getRegionPerformance(
            Long businessId, String email) {

        verifyBusinessOwnership(businessId, email);

        List<Object[]> results =
                analyticsRepository.getRegionPerformance(businessId);

        return convertRegionResults(results);
    }

    // Regional performance - selected date range
    public List<RegionPerformanceDTO> getRegionPerformanceByDateRange(
            Long businessId,
            LocalDate startDate,
            LocalDate endDate,
            String email) {

        verifyBusinessOwnership(businessId, email);
        validateDateRange(startDate, endDate);

        List<Object[]> results =
                analyticsRepository.getRegionPerformanceByDateRange(
                        businessId, startDate, endDate);

        return convertRegionResults(results);
    }

    // Convert regional query results into DTOs
    private List<RegionPerformanceDTO> convertRegionResults(
            List<Object[]> results) {

        List<RegionPerformanceDTO> regions = new ArrayList<>();

        for (Object[] row : results) {

            String region = (String) row[0];

            Long totalOrders = ((Number) row[1]).longValue();
            Long unitsSold = ((Number) row[2]).longValue();

            BigDecimal revenue = toBigDecimal(row[3]);
            BigDecimal cost = toBigDecimal(row[4]);

            regions.add(new RegionPerformanceDTO(
                    region,
                    totalOrders,
                    unitsSold,
                    revenue,
                    cost,
                    revenue.subtract(cost)
            ));
        }

        return regions;
    }

    // Customer performance - all dates
    public List<CustomerPerformanceDTO> getCustomerPerformance(
            Long businessId, String email) {

        verifyBusinessOwnership(businessId, email);

        List<Object[]> results =
                analyticsRepository.getCustomerPerformance(businessId);

        return convertCustomerResults(results);
    }

    // Customer performance - selected date range
    public List<CustomerPerformanceDTO> getCustomerPerformanceByDateRange(
            Long businessId,
            LocalDate startDate,
            LocalDate endDate,
            String email) {

        verifyBusinessOwnership(businessId, email);
        validateDateRange(startDate, endDate);

        List<Object[]> results =
                analyticsRepository.getCustomerPerformanceByDateRange(
                        businessId, startDate, endDate);

        return convertCustomerResults(results);
    }

    // Convert customer query results into DTOs
    private List<CustomerPerformanceDTO> convertCustomerResults(
            List<Object[]> results) {

        List<CustomerPerformanceDTO> customers = new ArrayList<>();

        for (Object[] row : results) {

            Long customerId = row[0] != null ? ((Number) row[0]).longValue() : null;
            String customerName = (String) row[1];
            String customerEmail = (String) row[2];

            Long totalOrders = ((Number) row[3]).longValue();
            Long totalUnitsPurchased = ((Number) row[4]).longValue();

            BigDecimal totalSpent = toBigDecimal(row[5]);

            customers.add(new CustomerPerformanceDTO(
                    customerId,
                    customerName,
                    customerEmail,
                    totalOrders,
                    totalUnitsPurchased,
                    totalSpent
            ));
        }

        return customers;
    }

    // Category performance - all dates
    public List<Map<String, Object>> getCategoryPerformance(Long businessId, String email) {
        verifyBusinessOwnership(businessId, email);
        return convertCategoryResults(analyticsRepository.getCategoryPerformance(businessId));
    }

    // Category performance - selected date range
    public List<Map<String, Object>> getCategoryPerformanceByDateRange(
            Long businessId, LocalDate startDate, LocalDate endDate, String email) {
        verifyBusinessOwnership(businessId, email);
        validateDateRange(startDate, endDate);
        return convertCategoryResults(analyticsRepository.getCategoryPerformanceByDateRange(businessId, startDate, endDate));
    }

    private List<Map<String, Object>> convertCategoryResults(List<Object[]> results) {
        List<Map<String, Object>> categories = new ArrayList<>();
        for (Object[] row : results) {
            String category = (String) row[0];
            long orders = ((Number) row[1]).longValue();
            long units = ((Number) row[2]).longValue();
            BigDecimal revenue = toBigDecimal(row[3]);
            BigDecimal cost = toBigDecimal(row[4]);
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("category", category);
            entry.put("totalOrders", orders);
            entry.put("unitsSold", units);
            entry.put("totalRevenue", revenue);
            entry.put("totalProfit", revenue.subtract(cost));
            categories.add(entry);
        }
        return categories;
    }

    // Extended BI insights: MoM/QoQ growth, returning customers, CLV, and segmentation
    public Map<String, Object> getBusinessInsights(
            Long businessId, LocalDate startDate, LocalDate endDate, String email) {
        verifyBusinessOwnership(businessId, email);
        boolean filtered = startDate != null && endDate != null;
        if (filtered) validateDateRange(startDate, endDate);

        DashboardSummaryDTO summary = filtered
                ? getDashboardSummaryByDateRange(businessId, startDate, endDate, email)
                : getDashboardSummary(businessId, email);

        List<CustomerPerformanceDTO> customerPerf = filtered
                ? getCustomerPerformanceByDateRange(businessId, startDate, endDate, email)
                : getCustomerPerformance(businessId, email);

        long activeCustomers = customerPerf.size();
        long returningCustomers = customerPerf.stream().filter(c -> c.getTotalOrders() != null && c.getTotalOrders() >= 2).count();
        BigDecimal returningPct = activeCustomers > 0
                ? BigDecimal.valueOf(returningCustomers * 100.0 / activeCustomers).setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        BigDecimal customerLifetimeValue = activeCustomers > 0
                ? summary.getTotalRevenue().divide(BigDecimal.valueOf(activeCustomers), 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        List<Customer> registeredCustomers = customerRepository.findByBusinessId(businessId);
        long individualCount = registeredCustomers.stream().filter(c -> !"Business".equalsIgnoreCase(c.getType())).count();
        long businessCount = registeredCustomers.stream().filter(c -> "Business".equalsIgnoreCase(c.getType())).count();

        LocalDate today = LocalDate.now();
        LocalDate curMonthStart = today.withDayOfMonth(1);
        LocalDate prevMonthStart = curMonthStart.minusMonths(1);
        LocalDate prevMonthEnd = curMonthStart.minusDays(1);
        DashboardSummaryDTO curMonth = getDashboardSummaryByDateRange(businessId, curMonthStart, today, email);
        DashboardSummaryDTO prevMonth = getDashboardSummaryByDateRange(businessId, prevMonthStart, prevMonthEnd, email);
        BigDecimal momGrowth = computeGrowthPercent(curMonth.getTotalRevenue(), prevMonth.getTotalRevenue());

        int curQ = today.get(IsoFields.QUARTER_OF_YEAR);
        LocalDate curQStart = LocalDate.of(today.getYear(), (curQ - 1) * 3 + 1, 1);
        LocalDate prevQEnd = curQStart.minusDays(1);
        int prevQ = prevQEnd.get(IsoFields.QUARTER_OF_YEAR);
        LocalDate prevQStart = LocalDate.of(prevQEnd.getYear(), (prevQ - 1) * 3 + 1, 1);
        DashboardSummaryDTO curQuarter = getDashboardSummaryByDateRange(businessId, curQStart, today, email);
        DashboardSummaryDTO prevQuarter = getDashboardSummaryByDateRange(businessId, prevQStart, prevQEnd, email);
        BigDecimal qoqGrowth = computeGrowthPercent(curQuarter.getTotalRevenue(), prevQuarter.getTotalRevenue());

        Map<String, Object> insights = new LinkedHashMap<>();
        insights.put("totalProducts", summary.getTotalProducts());
        insights.put("registeredCustomers", registeredCustomers.size());
        insights.put("averageOrderValue", summary.getAverageOrderValue());
        insights.put("returningCustomers", returningCustomers);
        insights.put("returningCustomerPercentage", returningPct);
        insights.put("customerLifetimeValue", customerLifetimeValue);
        insights.put("momRevenueGrowthPercent", momGrowth);
        insights.put("qoqRevenueGrowthPercent", qoqGrowth);
        insights.put("currentMonthRevenue", curMonth.getTotalRevenue());
        insights.put("previousMonthRevenue", prevMonth.getTotalRevenue());
        insights.put("currentQuarterRevenue", curQuarter.getTotalRevenue());
        insights.put("previousQuarterRevenue", prevQuarter.getTotalRevenue());
        insights.put("customerSegments", List.of(
                Map.of("segment", "Individual", "count", individualCount),
                Map.of("segment", "Business", "count", businessCount)
        ));
        return insights;
    }

    private BigDecimal computeGrowthPercent(BigDecimal current, BigDecimal previous) {
        if (previous == null || previous.compareTo(BigDecimal.ZERO) <= 0) {
            return null;
        }
        return current.subtract(previous)
                .multiply(BigDecimal.valueOf(100))
                .divide(previous, 2, RoundingMode.HALF_UP);
    }

    // Verify business ownership
    private void verifyBusinessOwnership(
            Long businessId, String email) {

        businessRepository.findByIdAndOwnerEmail(businessId, email)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Business not found or you do not have access"));
    }

    // Validate date range
    private void validateDateRange(
            LocalDate startDate, LocalDate endDate) {

        if (startDate == null || endDate == null) {
            throw new InvalidRequestException(
                    "Start date and end date are required");
        }

        if (startDate.isAfter(endDate)) {
            throw new InvalidRequestException(
                    "Start date cannot be after end date");
        }
    }

    // Convert database values into BigDecimal
    private BigDecimal toBigDecimal(Object value) {

        if (value instanceof BigDecimal) {
            return (BigDecimal) value;
        }

        if (value instanceof Number) {
            return BigDecimal.valueOf(
                    ((Number) value).doubleValue());
        }

        return BigDecimal.ZERO;
    }
}
