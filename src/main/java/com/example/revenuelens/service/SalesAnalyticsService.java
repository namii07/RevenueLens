
package com.example.revenuelens.service;

import com.example.revenuelens.dto.DashboardSummaryDTO;
import com.example.revenuelens.dto.RevenueTrendDTO;
import com.example.revenuelens.dto.ProductPerformanceDTO;
import com.example.revenuelens.dto.RegionPerformanceDTO;
import com.example.revenuelens.dto.CustomerPerformanceDTO;

import com.example.revenuelens.repository.BusinessRepository;
import com.example.revenuelens.repository.SalesAnalyticsRepository;

import com.example.revenuelens.exception.ResourceNotFoundException;
import com.example.revenuelens.exception.InvalidRequestException;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Service
public class SalesAnalyticsService {

    private final SalesAnalyticsRepository analyticsRepository;
    private final BusinessRepository businessRepository;

    public SalesAnalyticsService(
            SalesAnalyticsRepository analyticsRepository,
            BusinessRepository businessRepository) {

        this.analyticsRepository = analyticsRepository;
        this.businessRepository = businessRepository;
    }

    // Dashboard summary - all dates
    public DashboardSummaryDTO getDashboardSummary(
            Long businessId, String email) {

        verifyBusinessOwnership(businessId, email);

        Object[] result =
                analyticsRepository.getDashboardSummary(businessId);

        return convertDashboardSummary(result);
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

        return convertDashboardSummary(result);
    }

    // Convert dashboard query results into DTO
    private DashboardSummaryDTO convertDashboardSummary(
            Object[] result) {

        BigDecimal totalRevenue = toBigDecimal(result[0]);
        BigDecimal totalCost = toBigDecimal(result[1]);

        Long totalOrders = ((Number) result[2]).longValue();
        Long totalUnitsSold = ((Number) result[3]).longValue();

        BigDecimal totalProfit =
                totalRevenue.subtract(totalCost);

        BigDecimal profitMargin = BigDecimal.ZERO;

        if (totalRevenue.compareTo(BigDecimal.ZERO) > 0) {
            profitMargin = totalProfit
                    .multiply(BigDecimal.valueOf(100))
                    .divide(totalRevenue, 2, RoundingMode.HALF_UP);
        }

        return new DashboardSummaryDTO(
                totalRevenue,
                totalCost,
                totalProfit,
                profitMargin,
                totalOrders,
                totalUnitsSold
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

            trend.add(new RevenueTrendDTO(
                    date,
                    revenue,
                    cost,
                    revenue.subtract(cost)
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

            Long productId = ((Number) row[0]).longValue();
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

            Long customerId = ((Number) row[0]).longValue();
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
