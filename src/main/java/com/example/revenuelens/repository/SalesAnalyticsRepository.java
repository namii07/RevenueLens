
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
            COALESCE(SUM(t.quantity), 0),
            COUNT(DISTINCT COALESCE(CAST(t.customer.id AS string), NULLIF(LOWER(TRIM(t.customerName)), '')))
        FROM SalesTransaction t
        WHERE t.business.id = :businessId
          AND (t.status IS NULL OR LOWER(t.status) <> 'cancelled')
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
            COALESCE(SUM(t.quantity), 0),
            COUNT(DISTINCT COALESCE(CAST(t.customer.id AS string), NULLIF(LOWER(TRIM(t.customerName)), '')))
        FROM SalesTransaction t
        WHERE t.business.id = :businessId
          AND (t.status IS NULL OR LOWER(t.status) <> 'cancelled')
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
            SUM(t.quantity * t.unitCost),
            COUNT(DISTINCT t.externalOrderId),
            COALESCE(SUM(t.quantity), 0)
        FROM SalesTransaction t
        WHERE t.business.id = :businessId
          AND (t.status IS NULL OR LOWER(t.status) <> 'cancelled')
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
            MAX(p.id),
            COALESCE(p.name, NULLIF(TRIM(t.productName), ''), 'Unassigned Product'),
            COALESCE(p.category, 'General'),
            SUM(t.quantity),
            SUM(t.quantity * t.unitPrice),
            SUM(t.quantity * t.unitCost)
        FROM SalesTransaction t
        LEFT JOIN t.product p
        WHERE t.business.id = :businessId
          AND (t.status IS NULL OR LOWER(t.status) <> 'cancelled')
          AND (p.id IS NOT NULL OR (t.productName IS NOT NULL AND TRIM(t.productName) <> ''))
        GROUP BY COALESCE(p.name, NULLIF(TRIM(t.productName), ''), 'Unassigned Product'), COALESCE(p.category, 'General')
        ORDER BY SUM(t.quantity * t.unitPrice) DESC
    """)
    List<Object[]> getProductPerformance(
            @Param("businessId") Long businessId
    );

    // Product performance - selected date range
    @Query("""
        SELECT
            MAX(p.id),
            COALESCE(p.name, NULLIF(TRIM(t.productName), ''), 'Unassigned Product'),
            COALESCE(p.category, 'General'),
            SUM(t.quantity),
            SUM(t.quantity * t.unitPrice),
            SUM(t.quantity * t.unitCost)
        FROM SalesTransaction t
        LEFT JOIN t.product p
        WHERE t.business.id = :businessId
          AND (t.status IS NULL OR LOWER(t.status) <> 'cancelled')
          AND t.transactionDate BETWEEN :startDate AND :endDate
          AND (p.id IS NOT NULL OR (t.productName IS NOT NULL AND TRIM(t.productName) <> ''))
        GROUP BY COALESCE(p.name, NULLIF(TRIM(t.productName), ''), 'Unassigned Product'), COALESCE(p.category, 'General')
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
            COALESCE(NULLIF(TRIM(t.region), ''), 'General'),
            COUNT(DISTINCT t.externalOrderId),
            SUM(t.quantity),
            SUM(t.quantity * t.unitPrice),
            SUM(t.quantity * t.unitCost)
        FROM SalesTransaction t
        WHERE t.business.id = :businessId
          AND (t.status IS NULL OR LOWER(t.status) <> 'cancelled')
        GROUP BY COALESCE(NULLIF(TRIM(t.region), ''), 'General')
        ORDER BY SUM(t.quantity * t.unitPrice) DESC
    """)
    List<Object[]> getRegionPerformance(
            @Param("businessId") Long businessId
    );

    // Regional performance - selected date range
    @Query("""
        SELECT
            COALESCE(NULLIF(TRIM(t.region), ''), 'General'),
            COUNT(DISTINCT t.externalOrderId),
            SUM(t.quantity),
            SUM(t.quantity * t.unitPrice),
            SUM(t.quantity * t.unitCost)
        FROM SalesTransaction t
        WHERE t.business.id = :businessId
          AND (t.status IS NULL OR LOWER(t.status) <> 'cancelled')
          AND t.transactionDate BETWEEN :startDate AND :endDate
        GROUP BY COALESCE(NULLIF(TRIM(t.region), ''), 'General')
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
            MAX(c.id),
            COALESCE(c.name, NULLIF(TRIM(t.customerName), ''), 'Walk-in Customer'),
            COALESCE(c.email, ''),
            COUNT(DISTINCT t.externalOrderId),
            SUM(t.quantity),
            SUM(t.quantity * t.unitPrice)
        FROM SalesTransaction t
        LEFT JOIN t.customer c
        WHERE t.business.id = :businessId
          AND (t.status IS NULL OR LOWER(t.status) <> 'cancelled')
          AND (c.id IS NOT NULL OR (t.customerName IS NOT NULL AND TRIM(t.customerName) <> ''))
        GROUP BY COALESCE(c.name, NULLIF(TRIM(t.customerName), ''), 'Walk-in Customer'), COALESCE(c.email, '')
        ORDER BY SUM(t.quantity * t.unitPrice) DESC
    """)
    List<Object[]> getCustomerPerformance(
            @Param("businessId") Long businessId
    );

    // Customer performance - selected date range
    @Query("""
        SELECT
            MAX(c.id),
            COALESCE(c.name, NULLIF(TRIM(t.customerName), ''), 'Walk-in Customer'),
            COALESCE(c.email, ''),
            COUNT(DISTINCT t.externalOrderId),
            SUM(t.quantity),
            SUM(t.quantity * t.unitPrice)
        FROM SalesTransaction t
        LEFT JOIN t.customer c
        WHERE t.business.id = :businessId
          AND (t.status IS NULL OR LOWER(t.status) <> 'cancelled')
          AND t.transactionDate BETWEEN :startDate AND :endDate
          AND (c.id IS NOT NULL OR (t.customerName IS NOT NULL AND TRIM(t.customerName) <> ''))
        GROUP BY COALESCE(c.name, NULLIF(TRIM(t.customerName), ''), 'Walk-in Customer'), COALESCE(c.email, '')
        ORDER BY SUM(t.quantity * t.unitPrice) DESC
    """)
    List<Object[]> getCustomerPerformanceByDateRange(
            @Param("businessId") Long businessId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate
    );

    // Category performance - all dates
    @Query("""
        SELECT
            COALESCE(NULLIF(TRIM(p.category), ''), 'General'),
            COUNT(DISTINCT t.externalOrderId),
            SUM(t.quantity),
            SUM(t.quantity * t.unitPrice),
            SUM(t.quantity * t.unitCost)
        FROM SalesTransaction t
        LEFT JOIN t.product p
        WHERE t.business.id = :businessId
          AND (t.status IS NULL OR LOWER(t.status) <> 'cancelled')
        GROUP BY COALESCE(NULLIF(TRIM(p.category), ''), 'General')
        ORDER BY SUM(t.quantity * t.unitPrice) DESC
    """)
    List<Object[]> getCategoryPerformance(
            @Param("businessId") Long businessId
    );

    // Category performance - selected date range
    @Query("""
        SELECT
            COALESCE(NULLIF(TRIM(p.category), ''), 'General'),
            COUNT(DISTINCT t.externalOrderId),
            SUM(t.quantity),
            SUM(t.quantity * t.unitPrice),
            SUM(t.quantity * t.unitCost)
        FROM SalesTransaction t
        LEFT JOIN t.product p
        WHERE t.business.id = :businessId
          AND (t.status IS NULL OR LOWER(t.status) <> 'cancelled')
          AND t.transactionDate BETWEEN :startDate AND :endDate
        GROUP BY COALESCE(NULLIF(TRIM(p.category), ''), 'General')
        ORDER BY SUM(t.quantity * t.unitPrice) DESC
    """)
    List<Object[]> getCategoryPerformanceByDateRange(
            @Param("businessId") Long businessId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate
    );
}
