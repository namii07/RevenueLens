import React, { useState } from "react";
import {
  CheckCircle2,
  ChevronDown,
  ChevronRight,
  Clock3,
  Cpu,
  SkipForward,
  Wrench,
  XCircle,
} from "lucide-react";
import {
  buildAgentTraceSummary,
  formatDurationMs,
} from "../../utils/agentTraceUtils";

function StatusIcon({ status }) {
  if (status === "completed") return <CheckCircle2 size={13} />;
  if (status === "failed") return <XCircle size={13} />;
  if (status === "skipped") return <SkipForward size={13} />;
  return <Clock3 size={13} />;
}

const STATUS_LABELS = {
  completed: "Completed",
  partial: "Partial",
  failed: "Failed",
  skipped: "Skipped",
  pending: "Pending",
};

function AgentTrace({ trace, plan, intent, executionStatus }) {
  const [expanded, setExpanded] = useState(false);

  const summary = buildAgentTraceSummary({
    trace,
    plan,
    intent,
    executionStatus,
  });

  if (summary.steps.length === 0 && !summary.orchestratorStep) {
    return null;
  }

  const durationText = formatDurationMs(summary.totalDurationMs);

  return (
    <div className="ai-trace-box" aria-label="Agent execution trace">
      <button
        type="button"
        className="ai-trace-toggle"
        aria-expanded={expanded}
        onClick={() => setExpanded((prev) => !prev)}
      >
        <div className="ai-trace-toggle-left">
          {expanded ? <ChevronDown size={14} /> : <ChevronRight size={14} />}
          <Cpu size={13} />
          <span className="ai-trace-summary-title">
            Agent Execution Trace
          </span>
          <span className="ai-trace-meta-pill">
            {summary.steps.length} specialist{summary.steps.length === 1 ? "" : "s"}
          </span>
          {summary.totalToolCalls > 0 && (
            <span className="ai-trace-meta-pill">
              <Wrench size={10} /> {summary.totalToolCalls} tool{summary.totalToolCalls === 1 ? "" : "s"}
            </span>
          )}
          {durationText && (
            <span className="ai-trace-meta-pill">{durationText}</span>
          )}
        </div>

        <span className={`ai-trace-status ai-trace-status-${summary.overallStatus}`}>
          {STATUS_LABELS[summary.overallStatus] || "Completed"}
        </span>
      </button>

      {expanded && (
        <div className="ai-trace-body">
          {summary.orchestratorStep && (
            <div className="ai-trace-step ai-trace-step-orchestrator">
              <div className="ai-trace-step-header">
                <div className="ai-trace-step-name">
                  <span className={`ai-trace-icon ai-trace-icon-${summary.orchestratorStep.status}`}>
                    <StatusIcon status={summary.orchestratorStep.status} />
                  </span>
                  <strong>{summary.orchestratorStep.agentName}</strong>
                  {summary.intent && (
                    <span className="ai-trace-intent-chip">
                      Intent: {summary.intent}
                    </span>
                  )}
                </div>
                <span className={`ai-trace-step-badge ai-trace-status-${summary.orchestratorStep.status}`}>
                  {STATUS_LABELS[summary.orchestratorStep.status]}
                </span>
              </div>
              {summary.rationale && (
                <p className="ai-trace-step-detail">{summary.rationale}</p>
              )}
              {summary.selectedAgentNames.length > 0 && (
                <div className="ai-trace-selected-row">
                  <span>Selected:</span> {summary.selectedAgentNames.join(" → ")}
                </div>
              )}
            </div>
          )}

          {summary.steps.map((step, idx) => {
            const stepDuration = formatDurationMs(step.durationMs);
            return (
              <div
                className="ai-trace-step"
                key={`${step.agentKey}-${idx}`}
              >
                <div className="ai-trace-step-header">
                  <div className="ai-trace-step-name">
                    <span className="ai-trace-order">{idx + 1}</span>
                    <span className={`ai-trace-icon ai-trace-icon-${step.status}`}>
                      <StatusIcon status={step.status} />
                    </span>
                    <strong>{step.agentName}</strong>
                    {stepDuration && (
                      <span className="ai-trace-duration">{stepDuration}</span>
                    )}
                  </div>
                  <span className={`ai-trace-step-badge ai-trace-status-${step.status}`}>
                    {STATUS_LABELS[step.status] || step.status}
                  </span>
                </div>

                {step.tools.length > 0 && (
                  <div className="ai-trace-tools">
                    {step.tools.map((toolName) => (
                      <span className="ai-trace-tool-chip" key={toolName}>
                        <Wrench size={10} /> {toolName}
                      </span>
                    ))}
                  </div>
                )}

                {step.status !== "completed" && step.detail && (
                  <p className="ai-trace-step-detail ai-trace-step-warning">
                    {step.detail}
                  </p>
                )}
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}

export default AgentTrace;
