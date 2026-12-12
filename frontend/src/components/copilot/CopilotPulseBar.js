import React, { useState } from "react";
import {
  AlertTriangle,
  ChevronDown,
  ChevronUp,
  Info,
  RefreshCw,
  TrendingUp,
  X,
  Zap,
} from "lucide-react";

function SeverityIcon({ severity }) {
  if (severity === "warning") return <AlertTriangle size={13} />;
  if (severity === "opportunity") return <TrendingUp size={13} />;
  return <Info size={13} />;
}

function CopilotPulseBar({
  pulse,
  insights = [],
  loading,
  activeBusinessName,
  onRefresh,
  onDismiss,
  onAskFollowUp,
  disabled,
}) {
  const [collapsed, setCollapsed] = useState(false);

  if (!activeBusinessName) {
    return null;
  }

  return (
    <div className="copilot-pulse-panel" data-testid="copilot-pulse-panel">
      <div className="copilot-pulse-header">
        <button
          type="button"
          className="copilot-pulse-toggle"
          onClick={() => setCollapsed((v) => !v)}
        >
          <Zap size={13} className="copilot-pulse-zap" />
          <span className="copilot-pulse-title">Business Pulse</span>
          <span className="copilot-pulse-count">
            {insights.length > 0 ? `${insights.length} live` : "Checked"}
          </span>
          {collapsed ? <ChevronDown size={13} /> : <ChevronUp size={13} />}
        </button>

        <button
          type="button"
          className="copilot-pulse-refresh"
          onClick={onRefresh}
          disabled={loading}
          title="Refresh Business Pulse"
          aria-label="Refresh Business Pulse"
        >
          <RefreshCw size={12} className={loading ? "copilot-spin-icon" : ""} />
        </button>
      </div>

      {!collapsed && (
        <div className="copilot-pulse-body">
          {loading && insights.length === 0 ? (
            <div className="copilot-pulse-empty">Analyzing live workspace metrics...</div>
          ) : pulse && !pulse.sufficientData ? (
            <div className="copilot-pulse-empty">{pulse.statusMessage}</div>
          ) : insights.length === 0 ? (
            <div className="copilot-pulse-empty">
              {pulse?.statusMessage || "No active Business Pulse alerts."}
            </div>
          ) : (
            <div className="copilot-pulse-cards">
              {insights.map((item) => (
                <div
                  key={item.id}
                  className={`copilot-pulse-card is-${item.severity || "info"}`}
                >
                  <div className="copilot-pulse-card-top">
                    <span className={`copilot-pulse-sev is-${item.severity || "info"}`}>
                      <SeverityIcon severity={item.severity} />
                      <span>{item.title}</span>
                    </span>
                    <button
                      type="button"
                      className="copilot-pulse-dismiss"
                      onClick={() => onDismiss(item.id)}
                      aria-label="Dismiss insight"
                      title="Dismiss"
                    >
                      <X size={12} />
                    </button>
                  </div>
                  <p className="copilot-pulse-summary">{item.summary}</p>
                  <div className="copilot-pulse-meta" title={item.derivation}>
                    <span>{item.comparisonPeriod}</span>
                    {item.followUpPrompt && (
                      <button
                        type="button"
                        className="copilot-pulse-ask-btn"
                        onClick={() => onAskFollowUp(item.followUpPrompt)}
                        disabled={disabled}
                      >
                        Investigate
                      </button>
                    )}
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      )}
    </div>
  );
}

export default CopilotPulseBar;
