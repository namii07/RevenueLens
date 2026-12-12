const AGENT_LABELS = {
  orchestrator: "Orchestrator Agent",
  revenue_analyst: "Revenue Analyst Agent",
  product_intelligence: "Product Intelligence Agent",
  customer_intelligence: "Customer Intelligence Agent",
  regional_intelligence: "Regional Intelligence Agent",
  document_research: "Document Research Agent",
  strategy_advisor: "Strategy Advisor Agent",
};

export function normalizeExecutionStatus(status) {
  const s = String(status || "").toUpperCase();
  if (s === "COMPLETED") return "completed";
  if (s === "PARTIAL_SUCCESS") return "partial";
  if (s === "PARTIAL_PENDING" || s.includes("PENDING") || s.includes("SKIPPED")) {
    return "skipped";
  }
  if (s === "FAILED" || s.includes("FAIL")) return "failed";
  if (s === "RUNNING" || s === "PLANNED" || s === "INITIALIZED") return "pending";
  return "completed";
}

export function formatDurationMs(ms) {
  const num = Number(ms);
  if (!Number.isFinite(num) || num <= 0) return "";
  if (num < 1000) return `${Math.round(num)}ms`;
  return `${(num / 1000).toFixed(1)}s`;
}

/**
 * Converts backend LangGraph trace events + plan metadata into structured UI steps
 * preserving exact agent execution order, tool lists, durations, and failure/skip states.
 */
export function buildAgentTraceSummary({
  trace = [],
  plan = {},
  intent = "",
  executionStatus = "",
} = {}) {
  const safeTrace = Array.isArray(trace) ? trace : [];
  const safePlan = plan && typeof plan === "object" ? plan : {};

  const steps = [];
  const stepIndexByAgent = new Map();
  let totalDurationMs = 0;
  let totalToolCalls = 0;
  let orchestratorStep = null;

  safeTrace.forEach((evt) => {
    if (!evt || typeof evt !== "object") return;
    const eventType = String(evt.event || "").toUpperCase();
    const agentKey = String(evt.agentKey || "");
    const agentName = evt.agentName || AGENT_LABELS[agentKey] || agentKey || "Agent";
    const meta = evt.metadata && typeof evt.metadata === "object" ? evt.metadata : {};

    if (agentKey === "orchestrator") {
      if (!orchestratorStep) {
        orchestratorStep = {
          agentKey: "orchestrator",
          agentName,
          status: "completed",
          detail: evt.detail || "",
          tools: [],
          durationMs: 0,
        };
      }
      if (eventType === "EXECUTION_PLAN_CREATED" && evt.detail) {
        orchestratorStep.detail = evt.detail;
      } else if (eventType === "ORCHESTRATION_FAILED") {
        orchestratorStep.status = "failed";
        orchestratorStep.detail = evt.detail || "Orchestration failed.";
      }
      return;
    }

    if (eventType === "AGENT_COMPLETED" || eventType === "AGENT_FAILED" || eventType === "AGENT_SKIPPED") {
      const status =
        eventType === "AGENT_COMPLETED"
          ? "completed"
          : eventType === "AGENT_FAILED"
          ? "failed"
          : "skipped";
      const tools = Array.isArray(meta.toolsCalled) ? meta.toolsCalled : [];
      const durationMs = Number(meta.durationMs || 0);

      if (durationMs > 0) totalDurationMs += durationMs;
      totalToolCalls += tools.length;

      const entry = {
        agentKey,
        agentName,
        status,
        detail: evt.detail || "",
        tools,
        durationMs,
      };
      stepIndexByAgent.set(agentKey, steps.length);
      steps.push(entry);
    }
  });

  // Include any planned agents that have not executed or were never reached cleanly as pending
  const plannedAgents = Array.isArray(safePlan.selectedAgents) ? [...safePlan.selectedAgents] : [];
  if (safePlan.requiresStrategyAdvisor && !plannedAgents.includes("strategy_advisor")) {
    plannedAgents.push("strategy_advisor");
  }
  plannedAgents.forEach((key) => {
    if (!stepIndexByAgent.has(key)) {
      steps.push({
        agentKey: key,
        agentName: AGENT_LABELS[key] || key,
        status: executionStatus === "FAILED" ? "skipped" : "pending",
        detail:
          executionStatus === "FAILED"
            ? "Skipped after upstream failure."
            : "Pending execution.",
        tools: [],
        durationMs: 0,
      });
    }
  });

  const selectedNames = plannedAgents.map((k) => AGENT_LABELS[k] || k);

  return {
    intent: intent || safePlan.intent || "",
    complexity: safePlan.complexity || "",
    rationale: safePlan.rationale || orchestratorStep?.detail || "",
    selectedAgents: plannedAgents,
    selectedAgentNames: selectedNames,
    orchestratorStep,
    steps,
    agentCount: steps.length + (orchestratorStep ? 1 : 0),
    totalToolCalls,
    totalDurationMs,
    overallStatus: normalizeExecutionStatus(executionStatus),
  };
}
