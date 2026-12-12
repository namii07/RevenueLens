package com.example.revenuelens.copilot;

import com.example.revenuelens.dto.CopilotDTOs.CopilotContextDTO;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Phase 2 Intelligent Request Router for RevenueLens Copilot.
 * Combines rule signals, active page context, and safe fallback classification
 * while delegating deep multi-agent semantic refinement to the FastAPI orchestrator.
 */
@Service
public class CopilotRouterService {

    private static final Pattern REPORT_ACTION_PATTERN = Pattern.compile(
            "\\b(create|generate|export|download|prepare|build)\\b.*\\b(report|csv|excel|xlsx|pdf|summary export)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern FORECAST_PATTERN = Pattern.compile(
            "\\b(forecast|predict|projection|projected|next quarter|next month|expected revenue|trajectory)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern ANOMALY_PATTERN = Pattern.compile(
            "\\b(anomal|unusual|spike|drop|outlier|declin|at[- ]?risk|churn|inactiv|suspicious|cancelled|pending|low[- ]?stock)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern DOCUMENT_PATTERN = Pattern.compile(
            "\\b(uploaded|document|documents|pdf|docx|txt|file|contract|policy|warranty|q3 report|q4 report|knowledge base|report says)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern GENERAL_EXPLAIN_PATTERN = Pattern.compile(
            "^\\s*(what is|explain|define|how does|write a|draft an? email|compare java|debug)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern BUSINESS_POSSESSIVE_PATTERN = Pattern.compile(
            "\\b(my|our|this business|current business|mine|company|workspace|revenue|profit|margin|sales|orders|aov|average order|products?|skus?|customers?|clients?|regions?|transactions?|top[- ]selling|best[- ]performing)\\b",
            Pattern.CASE_INSENSITIVE
    );

    public record CopilotRoutingDecision(
            CopilotRouteType routeType,
            CopilotContextDTO verifiedContext
    ) {}

    public CopilotRoutingDecision route(String message, CopilotContextDTO verifiedContext) {
        String text = message == null ? "" : message.trim();
        if (text.isBlank()) {
            return new CopilotRoutingDecision(CopilotRouteType.GENERAL_CHAT, verifiedContext);
        }

        String lower = text.toLowerCase(Locale.ROOT);
        boolean hasBusiness = verifiedContext != null && verifiedContext.businessId() != null;
        String page = verifiedContext != null && verifiedContext.currentPage() != null
                ? verifiedContext.currentPage().toLowerCase(Locale.ROOT)
                : "";

        boolean isAction = REPORT_ACTION_PATTERN.matcher(lower).find();
        boolean isForecast = FORECAST_PATTERN.matcher(lower).find();
        boolean isAnomaly = ANOMALY_PATTERN.matcher(lower).find();
        boolean isDoc = DOCUMENT_PATTERN.matcher(lower).find();
        boolean hasBizTerms = BUSINESS_POSSESSIVE_PATTERN.matcher(lower).find();
        boolean hasPossessiveBiz = containsPersonalBusinessReference(lower);
        boolean startsGeneralExplain = GENERAL_EXPLAIN_PATTERN.matcher(lower).find()
                && !lower.matches("^\\s*what\\s+(?:is|are|was|were)\\s+(?:my|our)\\b.*");

        // Contextual triggers from current RevenueLens page (only when ambiguous/workspace-directed)
        boolean pageContextualAsk = hasBusiness && (
                lower.contains("focus on")
                        || lower.contains("at risk")
                        || lower.contains("current performance")
                        || lower.contains("this report")
                        || lower.contains("this page")
                        || lower.contains("unusual transactions")
                        || (page.contains("product") && lower.contains("which product"))
                        || (page.contains("customer") && lower.contains("which customer"))
                        || (page.contains("transaction") && lower.contains("transaction"))
        );

        // Unrelated general-purpose question -> GENERAL_CHAT without touching business database
        if (!isAction && !isForecast && !isAnomaly && !isDoc && !hasPossessiveBiz && !pageContextualAsk) {
            if (!hasBizTerms || startsGeneralExplain) {
                return new CopilotRoutingDecision(CopilotRouteType.GENERAL_CHAT, verifiedContext);
            }
        }

        if (isAction) {
            return new CopilotRoutingDecision(CopilotRouteType.ACTION_REQUEST, verifiedContext);
        }

        if (isDoc && hasDatabaseMetricsOrComparison(lower, hasBizTerms, isForecast, isAnomaly)) {
            return new CopilotRoutingDecision(CopilotRouteType.MIXED_QUERY, verifiedContext);
        }

        if (startsGeneralExplain && (hasPossessiveBiz || hasBizTerms)) {
            return new CopilotRoutingDecision(CopilotRouteType.MIXED_QUERY, verifiedContext);
        }

        if (isDoc) {
            return new CopilotRoutingDecision(CopilotRouteType.DOCUMENT_QUERY, verifiedContext);
        }

        if (isForecast) {
            return new CopilotRoutingDecision(CopilotRouteType.FORECASTING, verifiedContext);
        }

        if (isAnomaly) {
            return new CopilotRoutingDecision(CopilotRouteType.ANOMALY_DETECTION, verifiedContext);
        }

        if (hasPossessiveBiz || pageContextualAsk || (hasBusiness && hasBizTerms)) {
            return new CopilotRoutingDecision(CopilotRouteType.BUSINESS_ANALYTICS, verifiedContext);
        }

        return new CopilotRoutingDecision(CopilotRouteType.GENERAL_CHAT, verifiedContext);
    }

    private boolean containsPersonalBusinessReference(String lower) {
        return lower.contains(" my ")
                || lower.startsWith("my ")
                || lower.contains(" mine")
                || lower.contains(" our ")
                || lower.startsWith("our ")
                || lower.contains("this business")
                || lower.contains("actual database");
    }

    private boolean hasDatabaseMetricsOrComparison(String lower, boolean hasBizTerms, boolean isForecast, boolean isAnomaly) {
        boolean hasMetricWord = lower.contains("revenue")
                || lower.contains("profit")
                || lower.contains("margin")
                || lower.contains("sales")
                || lower.contains("orders")
                || lower.contains("database")
                || lower.contains("customers")
                || lower.contains("products")
                || lower.contains("compare");
        return isForecast || isAnomaly || (hasBizTerms && hasMetricWord);
    }
}
