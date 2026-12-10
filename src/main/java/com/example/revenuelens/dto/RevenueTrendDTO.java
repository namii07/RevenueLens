
package com.example.revenuelens.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public class RevenueTrendDTO {

    private LocalDate date;
    private BigDecimal revenue;
    private BigDecimal cost;
    private BigDecimal profit;
    private Long orders;
    private Long unitsSold;

    public RevenueTrendDTO() {
    }

    public RevenueTrendDTO(
            LocalDate date,
            BigDecimal revenue,
            BigDecimal cost,
            BigDecimal profit) {

        this(date, revenue, cost, profit, 0L, 0L);
    }

    public RevenueTrendDTO(
            LocalDate date,
            BigDecimal revenue,
            BigDecimal cost,
            BigDecimal profit,
            Long orders,
            Long unitsSold) {

        this.date = date;
        this.revenue = revenue;
        this.cost = cost;
        this.profit = profit;
        this.orders = orders;
        this.unitsSold = unitsSold;
    }

    public LocalDate getDate() {
        return date;
    }

    public void setDate(LocalDate date) {
        this.date = date;
    }

    public BigDecimal getRevenue() {
        return revenue;
    }

    public void setRevenue(BigDecimal revenue) {
        this.revenue = revenue;
    }

    public BigDecimal getCost() {
        return cost;
    }

    public void setCost(BigDecimal cost) {
        this.cost = cost;
    }

    public BigDecimal getProfit() {
        return profit;
    }

    public void setProfit(BigDecimal profit) {
        this.profit = profit;
    }

    public Long getOrders() {
        return orders;
    }

    public void setOrders(Long orders) {
        this.orders = orders;
    }

    public Long getUnitsSold() {
        return unitsSold;
    }

    public void setUnitsSold(Long unitsSold) {
        this.unitsSold = unitsSold;
    }
}
