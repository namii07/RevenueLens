package com.example.revenuelens.service;

import com.example.revenuelens.dto.CopilotDTOs.BusinessPulseInsightDTO;
import com.example.revenuelens.dto.CopilotDTOs.BusinessPulseResponseDTO;
import com.example.revenuelens.dto.ProductPerformanceDTO;
import com.example.revenuelens.dto.RegionPerformanceDTO;
import com.example.revenuelens.entity.Business;
import com.example.revenuelens.entity.Product;
import com.example.revenuelens.entity.SalesTransaction;
import com.example.revenuelens.exception.ResourceNotFoundException;
import com.example.revenuelens.repository.BusinessRepository;
import com.example.revenuelens.repository.ProductRepository;
import com.example.revenuelens.repository.SalesTransactionRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Derives proactive, strictly evidence-backed Business Pulse insights from real MySQL records.
 * Never fabricates alerts; reports insufficient data explicitly when transaction history is sparse.
 */
@Service
public class BusinessPulseService {

    private final BusinessRepository businessRepository;
    private final SalesAnalyticsService analyticsService;
    private final SalesTransactionRepository transactionRepository;
    private final ProductRepository productRepository;

    public BusinessPulseService(
            BusinessRepository businessRepository,
            SalesAnalyticsService analyticsService,
            SalesTransactionRepository transactionRepository,
            ProductRepository productRepository) {
        this.businessRepository = businessRepository;
        this.analyticsService = analyticsService;
        this.transactionRepository = transactionRepository;
        this.productRepository = productRepository;
    }

    public BusinessPulseResponseDTO getPulse(Long businessId, String currentPage, String ownerEmail) {
        if (businessId == null) {
            return new BusinessPulseResponseDTO(
                    null,
                    null,
                    false,
                    "Select an active business workspace to inspect live Business Pulse insights.",
                    List.of()
            );
        }
        Business business = businessRepository.findByIdAndOwnerEmail(businessId, ownerEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Business not found or access denied"));
        return computePulseForBusiness(business, currentPage);
    }

    public BusinessPulseResponseDTO computePulseForBusiness(Business business, String currentPage) {
        Long bizId = business.getId();
        List<SalesTransaction> allTxns = transactionRepository.findByBusinessIdOrderByTransactionDateDescIdDesc(bizId);

        List<SalesTransaction> activeTxns = allTxns.stream()
                .filter(t -> !isCancelled(t) && t.getTransactionDate() != null)
                .toList();

        if (activeTxns.size() < 2) {
            return new BusinessPulseResponseDTO(
                    bizId,
                    business.getName(),
                    false,
                    activeTxns.isEmpty()
                            ? "No completed or active transactions recorded yet for " + business.getName() + "."
                            : "At least 2 non-cancelled transactions are required before reliable comparisons can be computed.",
                    List.of()
            );
        }

        List<BusinessPulseInsightDTO> candidates = new ArrayList<>();
        String ownerEmail = business.getOwner().getEmail();

        // 1. Month-over-month or latest vs previous active month revenue change
        TreeMap<YearMonth, BigDecimal> monthlyRev = new TreeMap<>();
        for (SalesTransaction t : activeTxns) {
            YearMonth ym = YearMonth.from(t.getTransactionDate());
            monthlyRev.merge(ym, txnAmount(t), BigDecimal::add);
        }
        if (monthlyRev.size() >= 2) {
            List<YearMonth> orderedMonths = new ArrayList<>(monthlyRev.keySet());
            YearMonth latestYm = orderedMonths.get(orderedMonths.size() - 1);
            YearMonth prevYm = orderedMonths.get(orderedMonths.size() - 2);
            BigDecimal latestVal = monthlyRev.get(latestYm);
            BigDecimal prevVal = monthlyRev.get(prevYm);
            if (prevVal.compareTo(BigDecimal.ZERO) > 0) {
                BigDecimal pct = latestVal.subtract(prevVal)
                        .multiply(BigDecimal.valueOf(100))
                        .divide(prevVal, 1, RoundingMode.HALF_UP);
                double pctNum = pct.doubleValue();
                if (Math.abs(pctNum) >= 10.0) {
                    String severity = pctNum <= -15.0 ? "warning" : (pctNum >= 15.0 ? "opportunity" : "info");
                    String dir = pctNum >= 0 ? "increased" : "declined";
                    candidates.add(new BusinessPulseInsightDTO(
                            "rev-" + bizId + "-" + latestYm + "-vs-" + prevYm,
                            "REVENUE_CHANGE",
                            severity,
                            "Revenue " + dir + " by " + pct.abs() + "% in " + latestYm,
                            String.format(
                                    "Active sales %s from %s (%s) to %s (%s).",
                                    dir, formatInr(prevVal), prevYm, formatInr(latestVal), latestYm
                            ),
                            prevYm + " vs " + latestYm,
                            "Computed from non-cancelled SalesTransaction totals grouped by month: ((" + latestVal + " - " + prevVal + ") / " + prevVal + ") * 100.",
                            "Break down what drove the revenue change between " + prevYm + " and " + latestYm + "."
                    ));
                }
            }
        }

        // 2. Unusual high-value transactions & elevated pending/cancelled ratio
        if (activeTxns.size() >= 4) {
            double[] amounts = activeTxns.stream().mapToDouble(t -> txnAmount(t).doubleValue()).toArray();
            double mean = Arrays.stream(amounts).average().orElse(0.0);
            double variance = Arrays.stream(amounts).map(a -> Math.pow(a - mean, 2)).average().orElse(0.0);
            double stdDev = Math.sqrt(variance);
            double threshold = mean + 1.8 * stdDev;

            if (stdDev > 0) {
                Optional<SalesTransaction> outlier = activeTxns.stream()
                        .filter(t -> txnAmount(t).doubleValue() >= threshold)
                        .max(Comparator.comparing(this::txnAmount));
                outlier.ifPresent(t -> {
                    BigDecimal val = txnAmount(t);
                    candidates.add(new BusinessPulseInsightDTO(
                            "outlier-" + bizId + "-" + t.getId(),
                            "UNUSUAL_TRANSACTION",
                            "info",
                            "High-value order detected (" + t.getExternalOrderId() + ")",
                            String.format(
                                    "Order %s on %s totaled %s vs business average of %s.",
                                    t.getExternalOrderId(), t.getTransactionDate(), formatInr(val), formatInr(BigDecimal.valueOf(mean))
                            ),
                            "vs Active Transaction Mean (" + activeTxns.size() + " orders)",
                            "Transaction amount exceeds mean + 1.8 * standard deviation (" + formatInr(BigDecimal.valueOf(threshold)) + ").",
                            "Investigate unusual transactions and check order " + t.getExternalOrderId() + " details."
                    ));
                });
            }
        }

        long cancelledOrPending = allTxns.stream()
                .filter(t -> t.getStatus() != null && (
                        "cancelled".equalsIgnoreCase(t.getStatus().trim())
                                || "pending".equalsIgnoreCase(t.getStatus().trim())))
                .count();
        if (!allTxns.isEmpty()) {
            double share = (cancelledOrPending * 100.0) / allTxns.size();
            if (share >= 15.0) {
                candidates.add(new BusinessPulseInsightDTO(
                        "status-ratio-" + bizId + "-" + allTxns.size(),
                        "UNUSUAL_TRANSACTION",
                        "warning",
                        String.format(Locale.ROOT, "%.1f%% of orders are Pending or Cancelled", share),
                        cancelledOrPending + " out of " + allTxns.size() + " transactions require fulfillment follow-up or cancellation review.",
                        "All " + allTxns.size() + " recorded transactions",
                        "Count of transactions with status Pending or Cancelled divided by total recorded transactions.",
                        "Show me the breakdown of Pending and Cancelled transactions and their revenue impact."
                ));
            }
        }

        // 3. Declining product sales OR product low stock / concentration
        List<ProductPerformanceDTO> topProducts = analyticsService.getProductPerformance(bizId, ownerEmail);
        List<Product> lowStock = productRepository.findByBusinessId(bizId).stream()
                .filter(p -> (p.getStock() != null ? p.getStock() : 0) <= 10)
                .toList();
        if (!lowStock.isEmpty()) {
            Product lowest = lowStock.stream()
                    .min(Comparator.comparingInt(p -> p.getStock() != null ? p.getStock() : 0))
                    .orElse(lowStock.get(0));
            candidates.add(new BusinessPulseInsightDTO(
                    "low-stock-" + bizId + "-" + lowest.getId(),
                    "PRODUCT_PERFORMANCE",
                    "warning",
                    lowStock.size() + " catalog SKU(s) at low inventory (<= 10 units)",
                    lowest.getName() + " has only " + (lowest.getStock() != null ? lowest.getStock() : 0) + " unit(s) remaining in stock.",
                    "Current catalog inventory vs <= 10 unit threshold",
                    "Filtered Product.stock <= 10 across business catalog SKUs.",
                    "Which products have low stock or need restocking priority?"
            ));
        } else if (monthlyRev.size() >= 2 && !topProducts.isEmpty()) {
            List<YearMonth> orderedMonths = new ArrayList<>(monthlyRev.keySet());
            YearMonth latestYm = orderedMonths.get(orderedMonths.size() - 1);
            YearMonth prevYm = orderedMonths.get(orderedMonths.size() - 2);
            Map<String, BigDecimal> prevProdRev = new HashMap<>();
            Map<String, BigDecimal> latestProdRev = new HashMap<>();
            for (SalesTransaction t : activeTxns) {
                YearMonth ym = YearMonth.from(t.getTransactionDate());
                String pName = t.getProduct() != null ? t.getProduct().getName()
                        : (t.getProductName() != null ? t.getProductName() : "Unknown");
                if (ym.equals(prevYm)) prevProdRev.merge(pName, txnAmount(t), BigDecimal::add);
                else if (ym.equals(latestYm)) latestProdRev.merge(pName, txnAmount(t), BigDecimal::add);
            }
            for (Map.Entry<String, BigDecimal> entry : prevProdRev.entrySet()) {
                BigDecimal cur = latestProdRev.getOrDefault(entry.getKey(), BigDecimal.ZERO);
                if (entry.getValue().compareTo(BigDecimal.ZERO) > 0 && cur.compareTo(entry.getValue()) < 0) {
                    BigDecimal dropPct = entry.getValue().subtract(cur)
                            .multiply(BigDecimal.valueOf(100))
                            .divide(entry.getValue(), 1, RoundingMode.HALF_UP);
                    if (dropPct.doubleValue() >= 20.0) {
                        candidates.add(new BusinessPulseInsightDTO(
                                "prod-decline-" + bizId + "-" + latestYm,
                                "PRODUCT_PERFORMANCE",
                                "warning",
                                entry.getKey() + " sales declined " + dropPct + "%",
                                entry.getKey() + " dropped from " + formatInr(entry.getValue()) + " in " + prevYm + " to " + formatInr(cur) + " in " + latestYm + ".",
                                prevYm + " vs " + latestYm,
                                "Product revenue compared across the last two active months.",
                                "Analyze why " + entry.getKey() + " declined in " + latestYm + " and suggest next actions."
                        ));
                        break;
                    }
                }
            }
        }

        // 4. Customer inactivity (> 45 days since last order vs latest business transaction date)
        LocalDate latestBizDate = activeTxns.stream()
                .map(SalesTransaction::getTransactionDate)
                .max(LocalDate::compareTo)
                .orElse(LocalDate.now());
        Map<String, LocalDate> lastOrderByCustomer = new LinkedHashMap<>();
        for (SalesTransaction t : activeTxns) {
            String cName = (t.getCustomer() != null && t.getCustomer().getName() != null)
                    ? t.getCustomer().getName() : t.getCustomerName();
            if (cName == null || cName.isBlank()) continue;
            lastOrderByCustomer.merge(cName, t.getTransactionDate(), (a, b) -> a.isAfter(b) ? a : b);
        }
        List<Map.Entry<String, LocalDate>> inactiveCustomers = lastOrderByCustomer.entrySet().stream()
                .filter(e -> ChronoUnit.DAYS.between(e.getValue(), latestBizDate) >= 45)
                .sorted(Map.Entry.comparingByValue())
                .toList();
        if (!inactiveCustomers.isEmpty()) {
            var sample = inactiveCustomers.get(0);
            long daysGap = ChronoUnit.DAYS.between(sample.getValue(), latestBizDate);
            candidates.add(new BusinessPulseInsightDTO(
                    "cust-inactive-" + bizId + "-" + latestBizDate,
                    "CUSTOMER_INACTIVITY",
                    "info",
                    inactiveCustomers.size() + " customer(s) inactive 45+ days",
                    sample.getKey() + " has not placed an order for " + daysGap + " days (last order " + sample.getValue() + ").",
                    "Days elapsed relative to latest recorded transaction (" + latestBizDate + ")",
                    "Grouped active transactions by customer latest transaction_date where gap >= 45 days.",
                    "Which customers are inactive or at risk, and how should I re-engage them?"
            ));
        }

        // 5. Emerging regional leader / growth opportunity
        List<RegionPerformanceDTO> regions = analyticsService.getRegionPerformance(bizId, ownerEmail);
        if (regions != null && !regions.isEmpty()) {
            RegionPerformanceDTO topRegion = regions.get(0);
            candidates.add(new BusinessPulseInsightDTO(
                    "region-top-" + bizId + "-" + topRegion.getRegion(),
                    "OPPORTUNITY",
                    "opportunity",
                    topRegion.getRegion() + " leads regional performance",
                    topRegion.getRegion() + " generated " + formatInr(topRegion.getTotalRevenue()) + " across " + topRegion.getTotalOrders() + " order(s).",
                    "All recorded active orders across regions",
                    "Aggregated completed/pending transaction revenue grouped by region.",
                    "Compare performance across all regions and highlight expansion opportunities."
            ));
        }

        // Prioritize insight aligned to the active page context if present
        prioritizeByPage(candidates, currentPage);
        List<BusinessPulseInsightDTO> topInsights = candidates.size() > 4 ? candidates.subList(0, 4) : candidates;

        return new BusinessPulseResponseDTO(
                bizId,
                business.getName(),
                true,
                topInsights.isEmpty()
                        ? "Business metrics are stable with no major anomalies triggered."
                        : "Live metrics analyzed across " + activeTxns.size() + " active transactions.",
                topInsights
        );
    }

    private void prioritizeByPage(List<BusinessPulseInsightDTO> list, String currentPage) {
        if (currentPage == null || currentPage.isBlank()) return;
        String lower = currentPage.toLowerCase(Locale.ROOT);
        String preferredCategory = null;
        if (lower.contains("product")) preferredCategory = "PRODUCT_PERFORMANCE";
        else if (lower.contains("customer")) preferredCategory = "CUSTOMER_INACTIVITY";
        else if (lower.contains("transaction")) preferredCategory = "UNUSUAL_TRANSACTION";
        else if (lower.contains("dashboard") || lower.contains("analytic")) preferredCategory = "REVENUE_CHANGE";

        if (preferredCategory != null) {
            final String cat = preferredCategory;
            list.sort(Comparator.comparingInt(item -> cat.equals(item.category()) ? 0 : 1));
        }
    }

    private boolean isCancelled(SalesTransaction t) {
        return t.getStatus() != null && "cancelled".equalsIgnoreCase(t.getStatus().trim());
    }

    private BigDecimal txnAmount(SalesTransaction t) {
        long qty = t.getQuantity() != null ? t.getQuantity() : 0;
        BigDecimal price = t.getUnitPrice() != null ? t.getUnitPrice() : BigDecimal.ZERO;
        return BigDecimal.valueOf(qty).multiply(price);
    }

    private String formatInr(BigDecimal amount) {
        NumberFormat fmt = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("en-IN"));
        fmt.setMaximumFractionDigits(2);
        return fmt.format(amount != null ? amount : BigDecimal.ZERO);
    }
}
