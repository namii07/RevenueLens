
package com.example.revenuelens.controller;

import com.example.revenuelens.dto.DashboardSummaryDTO;
import com.example.revenuelens.dto.RevenueTrendDTO;
import com.example.revenuelens.dto.ProductPerformanceDTO;
import com.example.revenuelens.dto.RegionPerformanceDTO;
import com.example.revenuelens.dto.CustomerPerformanceDTO;

import com.example.revenuelens.service.SalesAnalyticsService;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/analytics")
public class AnalyticsController {

    private final SalesAnalyticsService analyticsService;

    public AnalyticsController(
            SalesAnalyticsService analyticsService) {

        this.analyticsService = analyticsService;
    }

    // Dashboard summary - all dates
    @GetMapping("/dashboard/{businessId}")
    public DashboardSummaryDTO getDashboardSummary(
            @PathVariable Long businessId,
            Authentication authentication) {

        return analyticsService.getDashboardSummary(
                businessId, authentication.getName());
    }

    // Dashboard summary - selected date range
    @GetMapping("/dashboard/{businessId}/filter")
    public DashboardSummaryDTO getDashboardSummaryByDateRange(
            @PathVariable Long businessId,

            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate startDate,

            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate endDate,

            Authentication authentication) {

        return analyticsService.getDashboardSummaryByDateRange(
                businessId,
                startDate,
                endDate,
                authentication.getName());
    }

    // Revenue trend
    @GetMapping("/revenue-trend/{businessId}")
    public List<RevenueTrendDTO> getRevenueTrend(
            @PathVariable Long businessId,

            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate startDate,

            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate endDate,

            Authentication authentication) {

        return analyticsService.getRevenueTrend(
                businessId,
                startDate,
                endDate,
                authentication.getName());
    }

    // Product performance - all dates
    @GetMapping("/products/{businessId}")
    public List<ProductPerformanceDTO> getProductPerformance(
            @PathVariable Long businessId,
            Authentication authentication) {

        return analyticsService.getProductPerformance(
                businessId, authentication.getName());
    }

    // Product performance - date range
    @GetMapping("/products/{businessId}/filter")
    public List<ProductPerformanceDTO> getProductPerformanceByDateRange(
            @PathVariable Long businessId,

            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate startDate,

            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate endDate,

            Authentication authentication) {

        return analyticsService.getProductPerformanceByDateRange(
                businessId,
                startDate,
                endDate,
                authentication.getName());
    }

    // Regional performance - all dates
    @GetMapping("/regions/{businessId}")
    public List<RegionPerformanceDTO> getRegionPerformance(
            @PathVariable Long businessId,
            Authentication authentication) {

        return analyticsService.getRegionPerformance(
                businessId, authentication.getName());
    }

    // Regional performance - date range
    @GetMapping("/regions/{businessId}/filter")
    public List<RegionPerformanceDTO> getRegionPerformanceByDateRange(
            @PathVariable Long businessId,

            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate startDate,

            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate endDate,

            Authentication authentication) {

        return analyticsService.getRegionPerformanceByDateRange(
                businessId,
                startDate,
                endDate,
                authentication.getName());
    }

    // Customer performance - all dates
    @GetMapping("/customers/{businessId}")
    public List<CustomerPerformanceDTO> getCustomerPerformance(
            @PathVariable Long businessId,
            Authentication authentication) {

        return analyticsService.getCustomerPerformance(
                businessId, authentication.getName());
    }

    // Customer performance - date range
    @GetMapping("/customers/{businessId}/filter")
    public List<CustomerPerformanceDTO> getCustomerPerformanceByDateRange(
            @PathVariable Long businessId,

            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate startDate,

            @RequestParam
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate endDate,

            Authentication authentication) {

        return analyticsService.getCustomerPerformanceByDateRange(
                businessId,
                startDate,
                endDate,
                authentication.getName());
    }

    // Category performance - all dates
    @GetMapping("/categories/{businessId}")
    public List<Map<String, Object>> getCategoryPerformance(
            @PathVariable Long businessId,
            Authentication authentication) {
        return analyticsService.getCategoryPerformance(businessId, authentication.getName());
    }

    // Category performance - date range
    @GetMapping("/categories/{businessId}/filter")
    public List<Map<String, Object>> getCategoryPerformanceByDateRange(
            @PathVariable Long businessId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            Authentication authentication) {
        return analyticsService.getCategoryPerformanceByDateRange(
                businessId, startDate, endDate, authentication.getName());
    }

    // Extended business intelligence insights
    @GetMapping("/insights/{businessId}")
    public Map<String, Object> getBusinessInsights(
            @PathVariable Long businessId,
            Authentication authentication) {
        return analyticsService.getBusinessInsights(businessId, null, null, authentication.getName());
    }

    @GetMapping("/insights/{businessId}/filter")
    public Map<String, Object> getBusinessInsightsByDateRange(
            @PathVariable Long businessId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            Authentication authentication) {
        return analyticsService.getBusinessInsights(businessId, startDate, endDate, authentication.getName());
    }
}
