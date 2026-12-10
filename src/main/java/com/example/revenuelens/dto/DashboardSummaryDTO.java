package com.example.revenuelens.dto;

import java.math.BigDecimal;

public class DashboardSummaryDTO {

    private BigDecimal totalRevenue;
    private BigDecimal totalCost;
    private BigDecimal totalProfit;
    private BigDecimal profitMargin;

    private Long totalOrders;
    private Long totalUnitsSold;
    private Long totalCustomers;
    private Long totalProducts;
    private BigDecimal averageOrderValue;

    public DashboardSummaryDTO() {
    }

    public DashboardSummaryDTO(
            BigDecimal totalRevenue,
            BigDecimal totalCost,
            BigDecimal totalProfit,
            BigDecimal profitMargin,
            Long totalOrders,
            Long totalUnitsSold,
            Long totalCustomers) {

        this(totalRevenue, totalCost, totalProfit, profitMargin, totalOrders, totalUnitsSold, totalCustomers, 0L, BigDecimal.ZERO);
    }

    public DashboardSummaryDTO(
            BigDecimal totalRevenue,
            BigDecimal totalCost,
            BigDecimal totalProfit,
            BigDecimal profitMargin,
            Long totalOrders,
            Long totalUnitsSold,
            Long totalCustomers,
            Long totalProducts,
            BigDecimal averageOrderValue) {

        this.totalRevenue = totalRevenue;
        this.totalCost = totalCost;
        this.totalProfit = totalProfit;
        this.profitMargin = profitMargin;
        this.totalOrders = totalOrders;
        this.totalUnitsSold = totalUnitsSold;
        this.totalCustomers = totalCustomers;
        this.totalProducts = totalProducts;
        this.averageOrderValue = averageOrderValue;
    }

    public BigDecimal getTotalRevenue() {
        return totalRevenue;
    }

    public void setTotalRevenue(BigDecimal totalRevenue) {
        this.totalRevenue = totalRevenue;
    }

    public BigDecimal getTotalCost() {
        return totalCost;
    }

    public void setTotalCost(BigDecimal totalCost) {
        this.totalCost = totalCost;
    }

    public BigDecimal getTotalProfit() {
        return totalProfit;
    }

    public void setTotalProfit(BigDecimal totalProfit) {
        this.totalProfit = totalProfit;
    }

    public BigDecimal getProfitMargin() {
        return profitMargin;
    }

    public void setProfitMargin(BigDecimal profitMargin) {
        this.profitMargin = profitMargin;
    }

    public Long getTotalOrders() {
        return totalOrders;
    }

    public void setTotalOrders(Long totalOrders) {
        this.totalOrders = totalOrders;
    }

    public Long getTotalUnitsSold() {
        return totalUnitsSold;
    }

    public void setTotalUnitsSold(Long totalUnitsSold) {
        this.totalUnitsSold = totalUnitsSold;
    }

    public Long getTotalCustomers() {
        return totalCustomers;
    }

    public void setTotalCustomers(Long totalCustomers) {
        this.totalCustomers = totalCustomers;
    }

    public Long getTotalProducts() {
        return totalProducts;
    }

    public void setTotalProducts(Long totalProducts) {
        this.totalProducts = totalProducts;
    }

    public BigDecimal getAverageOrderValue() {
        return averageOrderValue;
    }

    public void setAverageOrderValue(BigDecimal averageOrderValue) {
        this.averageOrderValue = averageOrderValue;
    }
}
