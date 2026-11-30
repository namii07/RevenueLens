
package com.example.revenuelens.repository;

import com.example.revenuelens.entity.SalesTransaction;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;

public interface SalesAnalyticsRepository
        extends JpaRepository<SalesTransaction, Long> {

    // Dashboard summary - all dates
    @Query("""
        SELECT
            COALESCE(SUM(t.quantity * t.unitPrice), 0),
            COALESCE(SUM(t.quantity * t.unitCost), 0),
            COUNT(DISTINCT t.externalOrderId),
            COALESCE(SUM(t.quantity), 0)
        FROM SalesTransaction t
        WHERE t.business.id = :businessId
    """)
    Object[] getDashboardSummary(
            @Param("businessId") Long businessId
    );

    // Dashboard summary - selected date range
    @Query("""
        SELECT
            COALESCE(SUM(t.quantity * t.unitPrice), 0),
            COALESCE(SUM(t.quantity * t.unitCost), 0),
            COUNT(DISTINCT t.externalOrderId),
            COALESCE(SUM(t.quantity), 0)
        FROM SalesTransaction t
        WHERE t.business.id = :businessId
          AND t.transactionDate BETWEEN :startDate AND :endDate
    """)
    Object[] getDashboardSummaryByDateRange(
            @Param("businessId") Long businessId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate
    );

    // Revenue trend
    @Query("""
        SELECT
            t.transactionDate,
            SUM(t.quantity * t.unitPrice),
            SUM(t.quantity * t.unitCost)
        FROM SalesTransaction t
        WHERE t.business.id = :businessId
          AND t.transactionDate BETWEEN :startDate AND :endDate
        GROUP BY t.transactionDate
        ORDER BY t.transactionDate ASC
    """)
    List<Object[]> getRevenueTrend(
            @Param("businessId") Long businessId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate
    );

    // Product performance - all dates
    @Query("""
        SELECT
            p.id,
            p.name,
            p.category,
            SUM(t.quantity),
            SUM(t.quantity * t.unitPrice),
            SUM(t.quantity * t.unitCost)
        FROM SalesTransaction t
        JOIN t.product p
        WHERE t.business.id = :businessId
        GROUP BY p.id, p.name, p.category
        ORDER BY SUM(t.quantity * t.unitPrice) DESC
    """)
    List<Object[]> getProductPerformance(
            @Param("businessId") Long businessId
    );

    // Product performance - selected date range
    @Query("""
        SELECT
            p.id,
            p.name,
            p.category,
            SUM(t.quantity),
            SUM(t.quantity * t.unitPrice),
            SUM(t.quantity * t.unitCost)
        FROM SalesTransaction t
        JOIN t.product p
        WHERE t.business.id = :businessId
          AND t.transactionDate BETWEEN :startDate AND :endDate
        GROUP BY p.id, p.name, p.category
        ORDER BY SUM(t.quantity * t.unitPrice) DESC
    """)
    List<Object[]> getProductPerformanceByDateRange(
            @Param("businessId") Long businessId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate
    );

    // Regional performance - all dates
    @Query("""
        SELECT
            t.region,
            COUNT(DISTINCT t.externalOrderId),
            SUM(t.quantity),
            SUM(t.quantity * t.unitPrice),
            SUM(t.quantity * t.unitCost)
        FROM SalesTransaction t
        WHERE t.business.id = :businessId
        GROUP BY t.region
        ORDER BY SUM(t.quantity * t.unitPrice) DESC
    """)
    List<Object[]> getRegionPerformance(
            @Param("businessId") Long businessId
    );

    // Regional performance - selected date range
    @Query("""
        SELECT
            t.region,
            COUNT(DISTINCT t.externalOrderId),
            SUM(t.quantity),
            SUM(t.quantity * t.unitPrice),
            SUM(t.quantity * t.unitCost)
        FROM SalesTransaction t
        WHERE t.business.id = :businessId
          AND t.transactionDate BETWEEN :startDate AND :endDate
        GROUP BY t.region
        ORDER BY SUM(t.quantity * t.unitPrice) DESC
    """)
    List<Object[]> getRegionPerformanceByDateRange(
            @Param("businessId") Long businessId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate
    );

    // Customer performance - all dates
    @Query("""
        SELECT
            c.id,
            c.name,
            c.email,
            COUNT(DISTINCT t.externalOrderId),
            SUM(t.quantity),
            SUM(t.quantity * t.unitPrice)
        FROM SalesTransaction t
        JOIN t.customer c
        WHERE t.business.id = :businessId
        GROUP BY c.id, c.name, c.email
        ORDER BY SUM(t.quantity * t.unitPrice) DESC
    """)
    List<Object[]> getCustomerPerformance(
            @Param("businessId") Long businessId
    );

    // Customer performance - selected date range
    @Query("""
        SELECT
            c.id,
            c.name,
            c.email,
            COUNT(DISTINCT t.externalOrderId),
            SUM(t.quantity),
            SUM(t.quantity * t.unitPrice)
        FROM SalesTransaction t
        JOIN t.customer c
        WHERE t.business.id = :businessId
          AND t.transactionDate BETWEEN :startDate AND :endDate
        GROUP BY c.id, c.name, c.email
        ORDER BY SUM(t.quantity * t.unitPrice) DESC
    """)
    List<Object[]> getCustomerPerformanceByDateRange(
            @Param("businessId") Long businessId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate
    );
}
