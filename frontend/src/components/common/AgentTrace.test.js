import { fireEvent, render, screen } from "@testing-library/react";
import AgentTrace from "./AgentTrace";
import { buildAgentTraceSummary, formatDurationMs } from "../../utils/agentTraceUtils";

describe("AgentTrace and agentTraceUtils", () => {
  test("maps backend trace events cleanly preserving order, tools, duration, and statuses", () => {
    const summary = buildAgentTraceSummary({
      intent: "strategy",
      executionStatus: "PARTIAL_SUCCESS",
      plan: {
        intent: "strategy",
        complexity: "multi_domain",
        selectedAgents: ["revenue_analyst", "document_research"],
        requiresStrategyAdvisor: true,
        rationale: "Combine live revenue metrics with Q3 PDF targets.",
      },
      trace: [
        {
          event: "REQUEST_RECEIVED",
          agentKey: "orchestrator",
          agentName: "Orchestrator Agent",
          status: "COMPLETED",
          detail: "Received query",
          metadata: {},
        },
        {
          event: "EXECUTION_PLAN_CREATED",
          agentKey: "orchestrator",
          agentName: "Orchestrator Agent",
          status: "COMPLETED",
          detail: "Combine live revenue metrics with Q3 PDF targets.",
          metadata: {},
        },
        {
          event: "AGENT_COMPLETED",
          agentKey: "revenue_analyst",
          agentName: "Revenue Analyst Agent",
          status: "COMPLETED",
          detail: "Completed revenue checks",
          metadata: { toolsCalled: ["get_revenue_summary", "get_monthly_revenue_trends"], durationMs: 420 },
        },
        {
          event: "AGENT_FAILED",
          agentKey: "document_research",
          agentName: "Document Research Agent",
          status: "FAILED",
          detail: "Document retrieval encountered a temporary timeout.",
          metadata: {},
        },
        {
          event: "AGENT_SKIPPED",
          agentKey: "strategy_advisor",
          agentName: "Strategy Advisor Agent",
          status: "SKIPPED_PENDING_PHASE_3",
          detail: "Skipped pending synthesis.",
          metadata: {},
        },
      ],
    });

    expect(summary.steps.map((s) => s.agentKey)).toEqual([
      "revenue_analyst",
      "document_research",
      "strategy_advisor",
    ]);
    expect(summary.steps[0].status).toBe("completed");
    expect(summary.steps[0].tools).toEqual(["get_revenue_summary", "get_monthly_revenue_trends"]);
    expect(summary.steps[1].status).toBe("failed");
    expect(summary.steps[2].status).toBe("skipped");
    expect(summary.totalToolCalls).toBe(2);
    expect(formatDurationMs(summary.totalDurationMs)).toBe("420ms");
    expect(formatDurationMs(1460)).toBe("1.5s");
    expect(summary.overallStatus).toBe("partial");
  });

  test("renders collapsed summary and expands on click to show orchestrator, tools, and errors", () => {
    const trace = [
      {
        event: "EXECUTION_PLAN_CREATED",
        agentKey: "orchestrator",
        agentName: "Orchestrator Agent",
        status: "COMPLETED",
        detail: "Routed product + document research.",
        metadata: {},
      },
      {
        event: "AGENT_COMPLETED",
        agentKey: "product_intelligence",
        agentName: "Product Intelligence Agent",
        status: "COMPLETED",
        detail: "Completed",
        metadata: { toolsCalled: ["get_product_performance_and_categories"], durationMs: 1200 },
      },
      {
        event: "AGENT_FAILED",
        agentKey: "document_research",
        agentName: "Document Research Agent",
        status: "FAILED",
        detail: "Gemini rate limit reached.",
        metadata: {},
      },
    ];

    render(
      <AgentTrace
        trace={trace}
        intent="strategy"
        executionStatus="PARTIAL_SUCCESS"
        plan={{
          selectedAgents: ["product_intelligence", "document_research"],
          requiresStrategyAdvisor: false,
          rationale: "Routed product + document research.",
        }}
      />
    );

    const toggle = screen.getByRole("button", { name: /Agent Execution Trace/i });
    expect(toggle).toHaveAttribute("aria-expanded", "false");
    expect(toggle).toHaveTextContent("2 specialists");
    expect(toggle).toHaveTextContent("1 tool");
    expect(toggle).toHaveTextContent("1.2s");
    expect(toggle).toHaveTextContent("Partial");

    fireEvent.click(toggle);
    expect(toggle).toHaveAttribute("aria-expanded", "true");
    expect(screen.getByText("Orchestrator Agent")).toBeInTheDocument();
    expect(screen.getByText("Product Intelligence Agent")).toBeInTheDocument();
    expect(screen.getByText("get_product_performance_and_categories")).toBeInTheDocument();
    expect(screen.getByText("Gemini rate limit reached.")).toBeInTheDocument();
  });

  test("returns nothing when trace and planned agents are empty", () => {
    const { container } = render(<AgentTrace trace={[]} plan={{}} />);
    expect(container.firstChild).toBeNull();
  });
});
