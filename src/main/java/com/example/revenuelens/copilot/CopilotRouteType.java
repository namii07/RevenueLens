package com.example.revenuelens.copilot;

/**
 * Intelligent request routing categories for RevenueLens Copilot (Phase 2).
 */
public enum CopilotRouteType {
    GENERAL_CHAT,
    BUSINESS_ANALYTICS,
    DOCUMENT_QUERY,
    FORECASTING,
    ANOMALY_DETECTION,
    ACTION_REQUEST,
    MIXED_QUERY;

    public static CopilotRouteType fromStringOrDefault(String raw, CopilotRouteType fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        String norm = raw.trim().toUpperCase().replace('-', '_').replace(' ', '_');
        for (CopilotRouteType val : values()) {
            if (val.name().equals(norm)) {
                return val;
            }
        }
        return fallback;
    }
}
