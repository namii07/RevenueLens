
package com.example.revenuelens.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public class RevenueTrendDTO {

    private LocalDate date;
    private BigDecimal revenue;
    private BigDecimal cost;
    private BigDecimal profit;

    public RevenueTrendDTO() {
    }

    public RevenueTrendDTO(
            LocalDate date,
            BigDecimal revenue,
            BigDecimal cost,
            BigDecimal profit) {

        this.date = date;
        this.revenue = revenue;
        this.cost = cost;
        this.profit = profit;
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
}
