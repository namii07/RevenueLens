
package com.example.revenuelens.dto;

import java.math.BigDecimal;

public class CustomerPerformanceDTO {

    private Long customerId;
    private String customerName;
    private String email;

    private Long totalOrders;
    private Long totalUnitsPurchased;

    private BigDecimal totalSpent;

    public CustomerPerformanceDTO() {
    }

    public CustomerPerformanceDTO(
            Long customerId,
            String customerName,
            String email,
            Long totalOrders,
            Long totalUnitsPurchased,
            BigDecimal totalSpent) {

        this.customerId = customerId;
        this.customerName = customerName;
        this.email = email;
        this.totalOrders = totalOrders;
        this.totalUnitsPurchased = totalUnitsPurchased;
        this.totalSpent = totalSpent;
    }

    public Long getCustomerId() {
        return customerId;
    }

    public void setCustomerId(Long customerId) {
        this.customerId = customerId;
    }

    public String getCustomerName() {
        return customerName;
    }

    public void setCustomerName(String customerName) {
        this.customerName = customerName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public Long getTotalOrders() {
        return totalOrders;
    }

    public void setTotalOrders(Long totalOrders) {
        this.totalOrders = totalOrders;
    }

    public Long getTotalUnitsPurchased() {
        return totalUnitsPurchased;
    }

    public void setTotalUnitsPurchased(Long totalUnitsPurchased) {
        this.totalUnitsPurchased = totalUnitsPurchased;
    }

    public BigDecimal getTotalSpent() {
        return totalSpent;
    }

    public void setTotalSpent(BigDecimal totalSpent) {
        this.totalSpent = totalSpent;
    }

    // Alias used by the frontend Reports page
    public BigDecimal getTotalRevenue() {
        return totalSpent;
    }
}
