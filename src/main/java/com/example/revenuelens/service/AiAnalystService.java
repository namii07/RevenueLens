package com.example.revenuelens.service;

import com.example.revenuelens.dto.CustomerPerformanceDTO;
import com.example.revenuelens.dto.DashboardSummaryDTO;
import com.example.revenuelens.dto.ProductPerformanceDTO;
import com.example.revenuelens.dto.RegionPerformanceDTO;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.IsoFields;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class AiAnalystService {

    private static final Pattern EXPLICIT_DOC_PATTERN = Pattern.compile(
            "\\b(upload(?:ed)?|document(?:s)?|doc|pdf|docx|txt|file(?:s)?|report(?:s)?|"
                    + "summari[sz]e|summary|target(?:s)?|expense(?:s)?|budget|forecast|projection|"
                    + "mentioned|according to|clause|policy|notes?)\\b|\\bq[1-4](?:\\s*20\\d{2})?\\b|\\bfy\\s*20\\d{2}\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern DB_ANALYTICS_PATTERN = Pattern.compile(
            "\\b(total revenue|my revenue|revenue|total profit|profit margin|gross profit|"
                    + "average order value|avg order|aov|total orders|total sales|units sold|"
                    + "highest revenue|best[- ]performing|top product|which product|best product|"
                    + "which region|best region|top region|best customer|top customer|total customers|"
                    + "compare this quarter|previous quarter|last quarter|this quarter|this month|last month|"
                    + "quarter over quarter|qoq|sales performance|business summary)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private final SalesAnalyticsService analyticsService;

    public AiAnalystService(SalesAnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    public boolean isDatabaseQuestion(String question) {
        if (question == null || question.isBlank()) {
            return false;
        }
        String normalized = question.trim();
        if (EXPLICIT_DOC_PATTERN.matcher(normalized).find()) {
            return false;
        }
        return DB_ANALYTICS_PATTERN.matcher(normalized).find();
    }

    public Map<String, Object> answerDatabaseQuestion(
            Long businessId,
            String businessName,
            String email,
            String question,
            String conversationId) {

        String resolvedConvId = (conversationId != null && !conversationId.isBlank())
                ? conversationId
                : UUID.randomUUID().toString();

        String q = question.toLowerCase(Locale.ROOT);
        DateWindow window = resolveDateWindow(q);

        String answer;
        String sourceScope;

        if (q.contains("quarter") && (q.contains("compare") || q.contains("previous") || q.contains("last") || q.contains("qoq"))) {
            answer = buildQuarterComparisonAnswer(businessId, businessName, email);
            sourceScope = "Quarter Comparison";
        } else if ((q.contains("month") && (q.contains("grow") || q.contains("compare") || q.contains("previous") || q.contains("last") || q.contains("mom")))
                || q.contains("month-over-month") || q.contains("mom")) {
            answer = buildMonthComparisonAnswer(businessId, businessName, email);
            sourceScope = "Month-over-Month Comparison";
        } else if (q.contains("average order") || q.contains("avg order") || q.contains("aov")) {
            answer = buildAverageOrderValueAnswer(businessId, businessName, email, window);
            sourceScope = "Average Order Value · " + window.label;
        } else if (q.contains("product")) {
            answer = buildTopProductAnswer(businessId, businessName, email, window);
            sourceScope = "Product Performance · " + window.label;
        } else if (q.contains("region")) {
            answer = buildTopRegionAnswer(businessId, businessName, email, window);
            sourceScope = "Regional Performance · " + window.label;
        } else if (q.contains("customer")) {
            answer = buildCustomerAnswer(businessId, businessName, email, window);
            sourceScope = "Customer Performance · " + window.label;
        } else {
            answer = buildFinancialSummaryAnswer(businessId, businessName, email, window);
            sourceScope = "Financial Summary · " + window.label;
        }

        return Map.of(
                "conversationId", resolvedConvId,
                "answer", answer,
                "route", "DATABASE",
                "sources", List.of(Map.of(
                        "documentName", "Database Analytics (" + businessName + ")",
                        "pageNumber", sourceScope
                )),
                "trace", List.of(),
                "intent", "database",
                "plan", Map.of(),
                "executionStatus", "COMPLETED"
        );
    }

    private String buildFinancialSummaryAnswer(Long businessId, String businessName, String email, DateWindow window) {
        DashboardSummaryDTO summary = fetchSummary(businessId, email, window);
        if (summary == null || summary.getTotalOrders() == null || summary.getTotalOrders() == 0) {
            return String.format(
                    "For %s (%s), there are currently no recorded sales transactions in the database.",
                    businessName, window.label);
        }

        BigDecimal aov = summary.getTotalOrders() > 0
                ? summary.getTotalRevenue().divide(BigDecimal.valueOf(summary.getTotalOrders()), 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        return String.format(
                "Based on live database records for %s (%s):\n"
                        + "- Total Revenue: %s\n"
                        + "- Total Cost: %s\n"
                        + "- Total Profit: %s (%.2f%% margin)\n"
                        + "- Total Orders: %d (%d units sold)\n"
                        + "- Average Order Value: %s\n"
                        + "- Active Customers: %d",
                businessName,
                window.label,
                formatCurrency(summary.getTotalRevenue()),
                formatCurrency(summary.getTotalCost()),
                formatCurrency(summary.getTotalProfit()),
                summary.getProfitMargin(),
                summary.getTotalOrders(),
                summary.getTotalUnitsSold(),
                formatCurrency(aov),
                summary.getTotalCustomers()
        );
    }

    private String buildAverageOrderValueAnswer(Long businessId, String businessName, String email, DateWindow window) {
        DashboardSummaryDTO summary = fetchSummary(businessId, email, window);
        if (summary == null || summary.getTotalOrders() == null || summary.getTotalOrders() == 0) {
            return String.format(
                    "No sales orders were found for %s (%s), so the average order value cannot be computed yet.",
                    businessName, window.label);
        }
        BigDecimal aov = summary.getTotalRevenue().divide(BigDecimal.valueOf(summary.getTotalOrders()), 2, RoundingMode.HALF_UP);
        return String.format(
                "For %s (%s), your Average Order Value (AOV) is %s across %d order(s) totaling %s in revenue.",
                businessName,
                window.label,
                formatCurrency(aov),
                summary.getTotalOrders(),
                formatCurrency(summary.getTotalRevenue())
        );
    }

    private String buildTopProductAnswer(Long businessId, String businessName, String email, DateWindow window) {
        List<ProductPerformanceDTO> products = window.filtered
                ? analyticsService.getProductPerformanceByDateRange(businessId, window.startDate, window.endDate, email)
                : analyticsService.getProductPerformance(businessId, email);

        if (products.isEmpty()) {
            return String.format(
                    "No product sales were recorded for %s (%s).",
                    businessName, window.label);
        }

        ProductPerformanceDTO top = products.get(0);
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(
                "Top-performing product for %s (%s): %s, generating %s in revenue (%s profit, %d units sold).",
                businessName,
                window.label,
                top.getProductName(),
                formatCurrency(top.getTotalRevenue()),
                formatCurrency(top.getTotalProfit()),
                top.getUnitsSold()));

        if (products.size() > 1) {
            sb.append("\n\nTop products breakdown:");
            for (int i = 0; i < Math.min(products.size(), 5); i++) {
                ProductPerformanceDTO p = products.get(i);
                sb.append(String.format("\n%d. %s — %s (%d units)",
                        i + 1, p.getProductName(), formatCurrency(p.getTotalRevenue()), p.getUnitsSold()));
            }
        }
        return sb.toString();
    }

    private String buildTopRegionAnswer(Long businessId, String businessName, String email, DateWindow window) {
        List<RegionPerformanceDTO> regions = window.filtered
                ? analyticsService.getRegionPerformanceByDateRange(businessId, window.startDate, window.endDate, email)
                : analyticsService.getRegionPerformance(businessId, email);

        if (regions.isEmpty()) {
            return String.format(
                    "No regional sales data was found for %s (%s).",
                    businessName, window.label);
        }

        RegionPerformanceDTO top = regions.get(0);
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(
                "Best-performing region for %s (%s): %s with %s in revenue across %d order(s) (%d units, %s profit).",
                businessName,
                window.label,
                top.getRegion(),
                formatCurrency(top.getTotalRevenue()),
                top.getTotalOrders(),
                top.getUnitsSold(),
                formatCurrency(top.getTotalProfit())));

        if (regions.size() > 1) {
            sb.append("\n\nRegional ranking:");
            for (int i = 0; i < Math.min(regions.size(), 5); i++) {
                RegionPerformanceDTO r = regions.get(i);
                sb.append(String.format("\n%d. %s — %s (%d orders)",
                        i + 1, r.getRegion(), formatCurrency(r.getTotalRevenue()), r.getTotalOrders()));
            }
        }
        return sb.toString();
    }

    private String buildCustomerAnswer(Long businessId, String businessName, String email, DateWindow window) {
        DashboardSummaryDTO summary = fetchSummary(businessId, email, window);
        List<CustomerPerformanceDTO> customers = window.filtered
                ? analyticsService.getCustomerPerformanceByDateRange(businessId, window.startDate, window.endDate, email)
                : analyticsService.getCustomerPerformance(businessId, email);

        if (customers.isEmpty()) {
            return String.format(
                    "For %s (%s), there are %d active customer(s) with recorded transactions.",
                    businessName, window.label, summary.getTotalCustomers());
        }

        CustomerPerformanceDTO top = customers.get(0);
        StringBuilder sb = new StringBuilder();
        sb.append(String.format(
                "For %s (%s), there are %d active transacting customer(s). Top customer is %s with %s spent across %d order(s).",
                businessName,
                window.label,
                summary.getTotalCustomers(),
                top.getCustomerName(),
                formatCurrency(top.getTotalRevenue()),
                top.getTotalOrders()));

        if (customers.size() > 1) {
            sb.append("\n\nTop customers:");
            for (int i = 0; i < Math.min(customers.size(), 5); i++) {
                CustomerPerformanceDTO c = customers.get(i);
                sb.append(String.format("\n%d. %s — %s (%d orders)",
                        i + 1, c.getCustomerName(), formatCurrency(c.getTotalRevenue()), c.getTotalOrders()));
            }
        }
        return sb.toString();
    }

    private String buildMonthComparisonAnswer(Long businessId, String businessName, String email) {
        LocalDate today = LocalDate.now();
        LocalDate currentStart = today.withDayOfMonth(1);
        LocalDate prevStart = currentStart.minusMonths(1);
        LocalDate prevEnd = currentStart.minusDays(1);

        DashboardSummaryDTO current = analyticsService.getDashboardSummaryByDateRange(businessId, currentStart, today, email);
        DashboardSummaryDTO previous = analyticsService.getDashboardSummaryByDateRange(businessId, prevStart, prevEnd, email);

        if ((current == null || current.getTotalOrders() == 0) && (previous == null || previous.getTotalOrders() == 0)) {
            return String.format(
                    "No sales transactions were recorded for %s in either this month (%s to %s) or last month (%s to %s).",
                    businessName, currentStart, today, prevStart, prevEnd);
        }

        BigDecimal curRev = current != null ? current.getTotalRevenue() : BigDecimal.ZERO;
        BigDecimal prevRev = previous != null ? previous.getTotalRevenue() : BigDecimal.ZERO;
        BigDecimal diff = curRev.subtract(prevRev);

        String changeText;
        if (prevRev.compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal pct = diff.multiply(BigDecimal.valueOf(100))
                    .divide(prevRev, 2, RoundingMode.HALF_UP);
            String sign = pct.compareTo(BigDecimal.ZERO) >= 0 ? "+" : "";
            changeText = sign + pct.toPlainString() + "% (" + (diff.compareTo(BigDecimal.ZERO) >= 0 ? "+" : "") + formatCurrency(diff) + ")";
        } else {
            changeText = "N/A (last month revenue was 0; current month is " + formatCurrency(curRev) + ")";
        }

        return String.format(
                "Month-over-Month Revenue Comparison for %s:\n"
                        + "- This Month (%s to %s): Revenue %s | Profit %s | Orders %d\n"
                        + "- Last Month (%s to %s): Revenue %s | Profit %s | Orders %d\n"
                        + "- Revenue Growth: %s",
                businessName,
                currentStart, today, formatCurrency(curRev), formatCurrency(current != null ? current.getTotalProfit() : BigDecimal.ZERO), current != null ? current.getTotalOrders() : 0,
                prevStart, prevEnd, formatCurrency(prevRev), formatCurrency(previous != null ? previous.getTotalProfit() : BigDecimal.ZERO), previous != null ? previous.getTotalOrders() : 0,
                changeText
        );
    }

    private String buildQuarterComparisonAnswer(Long businessId, String businessName, String email) {
        LocalDate today = LocalDate.now();
        int currentQuarter = today.get(IsoFields.QUARTER_OF_YEAR);
        int currentQuarterStartMonth = (currentQuarter - 1) * 3 + 1;
        LocalDate currentStart = LocalDate.of(today.getYear(), currentQuarterStartMonth, 1);
        LocalDate currentEnd = today;

        LocalDate prevEnd = currentStart.minusDays(1);
        int prevQuarter = prevEnd.get(IsoFields.QUARTER_OF_YEAR);
        int prevStartMonth = (prevQuarter - 1) * 3 + 1;
        LocalDate prevStart = LocalDate.of(prevEnd.getYear(), prevStartMonth, 1);

        DashboardSummaryDTO current = analyticsService.getDashboardSummaryByDateRange(businessId, currentStart, currentEnd, email);
        DashboardSummaryDTO previous = analyticsService.getDashboardSummaryByDateRange(businessId, prevStart, prevEnd, email);

        String currentLabel = "Q" + currentQuarter + " " + today.getYear() + " (" + currentStart + " to " + currentEnd + ")";
        String prevLabel = "Q" + prevQuarter + " " + prevEnd.getYear() + " (" + prevStart + " to " + prevEnd + ")";

        if (current.getTotalOrders() == 0 && previous.getTotalOrders() == 0) {
            return String.format(
                    "No sales transactions were recorded for %s in either %s or %s.",
                    businessName, currentLabel, prevLabel);
        }

        BigDecimal revDiff = current.getTotalRevenue().subtract(previous.getTotalRevenue());
        String changeText;
        if (previous.getTotalRevenue().compareTo(BigDecimal.ZERO) > 0) {
            BigDecimal pct = revDiff.multiply(BigDecimal.valueOf(100))
                    .divide(previous.getTotalRevenue(), 2, RoundingMode.HALF_UP);
            String dir = pct.compareTo(BigDecimal.ZERO) >= 0 ? "+" : "";
            changeText = dir + pct.toPlainString() + "% (" + (revDiff.compareTo(BigDecimal.ZERO) >= 0 ? "+" : "") + formatCurrency(revDiff) + ")";
        } else {
            changeText = "N/A (previous quarter revenue was 0)";
        }

        return String.format(
                "Quarter-over-Quarter Comparison for %s:\n"
                        + "- Current Quarter [%s]: Revenue %s | Profit %s | Orders %d\n"
                        + "- Previous Quarter [%s]: Revenue %s | Profit %s | Orders %d\n"
                        + "- Revenue Change: %s",
                businessName,
                currentLabel, formatCurrency(current.getTotalRevenue()), formatCurrency(current.getTotalProfit()), current.getTotalOrders(),
                prevLabel, formatCurrency(previous.getTotalRevenue()), formatCurrency(previous.getTotalProfit()), previous.getTotalOrders(),
                changeText
        );
    }

    private DashboardSummaryDTO fetchSummary(Long businessId, String email, DateWindow window) {
        return window.filtered
                ? analyticsService.getDashboardSummaryByDateRange(businessId, window.startDate, window.endDate, email)
                : analyticsService.getDashboardSummary(businessId, email);
    }

    private DateWindow resolveDateWindow(String q) {
        LocalDate today = LocalDate.now();
        if (q.contains("this month")) {
            return new DateWindow(true, today.withDayOfMonth(1), today, "This Month");
        }
        if (q.contains("last month") || q.contains("previous month")) {
            LocalDate firstOfLast = today.minusMonths(1).withDayOfMonth(1);
            LocalDate endOfLast = today.withDayOfMonth(1).minusDays(1);
            return new DateWindow(true, firstOfLast, endOfLast, "Last Month");
        }
        if (q.contains("last 30 days")) {
            return new DateWindow(true, today.minusDays(29), today, "Last 30 Days");
        }
        if (q.contains("last 90 days")) {
            return new DateWindow(true, today.minusDays(89), today, "Last 90 Days");
        }
        if (q.contains("this quarter")) {
            int qtr = today.get(IsoFields.QUARTER_OF_YEAR);
            LocalDate start = LocalDate.of(today.getYear(), (qtr - 1) * 3 + 1, 1);
            return new DateWindow(true, start, today, "This Quarter");
        }
        if (q.contains("last quarter") || q.contains("previous quarter")) {
            int qtr = today.get(IsoFields.QUARTER_OF_YEAR);
            LocalDate curStart = LocalDate.of(today.getYear(), (qtr - 1) * 3 + 1, 1);
            LocalDate prevEnd = curStart.minusDays(1);
            int pq = prevEnd.get(IsoFields.QUARTER_OF_YEAR);
            LocalDate prevStart = LocalDate.of(prevEnd.getYear(), (pq - 1) * 3 + 1, 1);
            return new DateWindow(true, prevStart, prevEnd, "Previous Quarter");
        }
        if (q.contains("this year")) {
            return new DateWindow(true, LocalDate.of(today.getYear(), 1, 1), today, "This Year");
        }
        return new DateWindow(false, null, null, "All Time");
    }

    private String formatCurrency(BigDecimal value) {
        BigDecimal safe = (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
        boolean negative = safe.signum() < 0;
        String plain = safe.abs().toPlainString();
        int dot = plain.indexOf('.');
        String intPart = dot >= 0 ? plain.substring(0, dot) : plain;
        String fracPart = dot >= 0 ? plain.substring(dot) : ".00";

        String grouped;
        if (intPart.length() <= 3) {
            grouped = intPart;
        } else {
            String lastThree = intPart.substring(intPart.length() - 3);
            String rest = intPart.substring(0, intPart.length() - 3);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < rest.length(); i++) {
                if (i > 0 && (rest.length() - i) % 2 == 0) {
                    sb.append(',');
                }
                sb.append(rest.charAt(i));
            }
            grouped = sb.append(',').append(lastThree).toString();
        }
        return (negative ? "-₹" : "₹") + grouped + fracPart;
    }

    private record DateWindow(boolean filtered, LocalDate startDate, LocalDate endDate, String label) {}
}
