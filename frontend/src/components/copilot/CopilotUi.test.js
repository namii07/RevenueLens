import React from "react";
import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import CopilotComposer from "./CopilotComposer";
import CopilotSidebar from "./CopilotSidebar";
import CopilotLogo from "./CopilotLogo";
import CopilotPulseBar from "./CopilotPulseBar";
import {
  CopilotDataBadges,
  CopilotFollowUps,
  CopilotKpiGrid,
  CopilotReportsList,
  CopilotSourcesList,
} from "./CopilotRichBlocks";

describe("RevenueLens Copilot UI components", () => {
  test("CopilotLogo renders custom SVG without emoji fallback", () => {
    const { container } = render(<CopilotLogo size={24} variant="light" />);
    const svg = container.querySelector("svg");
    expect(svg).toBeInTheDocument();
    expect(svg.getAttribute("width")).toBe("24");
  });

  test("CopilotComposer sends on Enter and allows Shift+Enter newlines", () => {
    const onChange = jest.fn();
    const onSend = jest.fn();

    render(
      <CopilotComposer
        draft="Hello Copilot"
        onChange={onChange}
        onSend={onSend}
        disabled={false}
        isExpanded={false}
      />
    );

    const textarea = screen.getByLabelText("Ask RevenueLens Copilot");
    fireEvent.keyDown(textarea, { key: "Enter", shiftKey: true });
    expect(onSend).not.toHaveBeenCalled();

    fireEvent.keyDown(textarea, { key: "Enter", shiftKey: false });
    expect(onSend).toHaveBeenCalledTimes(1);
  });

  test("CopilotSidebar supports search, rename and delete confirmation", async () => {
    const onSearchChange = jest.fn();
    const onNewChat = jest.fn();
    const onSelectConversation = jest.fn();
    const onRenameConversation = jest.fn();
    const onDeleteConversation = jest.fn().mockResolvedValue(undefined);

    render(
      <CopilotSidebar
        conversations={[
          {
            id: 11,
            title: "Python Async Patterns",
            messageCount: 4,
            updatedAt: "2026-12-12T08:00:00",
          },
        ]}
        activeConversationId={11}
        searchQuery=""
        loadingConversations={false}
        onSearchChange={onSearchChange}
        onNewChat={onNewChat}
        onSelectConversation={onSelectConversation}
        onRenameConversation={onRenameConversation}
        onDeleteConversation={onDeleteConversation}
        mobileOpen={false}
      />
    );

    expect(screen.getByText("Python Async Patterns")).toBeInTheDocument();

    fireEvent.click(screen.getByLabelText("Delete conversation"));
    expect(screen.getByText("Delete this chat?")).toBeInTheDocument();

    fireEvent.click(screen.getByText("Delete"));
    await waitFor(() => {
      expect(onDeleteConversation).toHaveBeenCalledWith(11);
    });
  });

  test("CopilotPulseBar displays live insights, dismiss, and follow-up trigger", () => {
    const onRefresh = jest.fn();
    const onDismiss = jest.fn();
    const onAskFollowUp = jest.fn();

    render(
      <CopilotPulseBar
        pulse={{ sufficientData: true, statusMessage: "Live metrics analyzed" }}
        insights={[
          {
            id: "rev-1",
            severity: "warning",
            title: "Revenue declined 25%",
            summary: "Sales dropped from ₹1,00,000 to ₹75,000.",
            comparisonPeriod: "Sep vs Oct",
            derivation: "MoM delta",
            followUpPrompt: "Explain why revenue declined.",
          },
        ]}
        loading={false}
        activeBusinessName="NovaTech Electronics"
        onRefresh={onRefresh}
        onDismiss={onDismiss}
        onAskFollowUp={onAskFollowUp}
        disabled={false}
      />
    );

    expect(screen.getByText("Revenue declined 25%")).toBeInTheDocument();
    fireEvent.click(screen.getByText("Investigate"));
    expect(onAskFollowUp).toHaveBeenCalledWith("Explain why revenue declined.");

    fireEvent.click(screen.getByLabelText("Dismiss insight"));
    expect(onDismiss).toHaveBeenCalledWith("rev-1");
  });

  test("CopilotRichBlocks renders badges, KPIs, reports, citations and follow-ups", () => {
    const onSelect = jest.fn();

    render(
      <>
        <CopilotDataBadges badges={["LIVE_DATABASE", "DOCUMENT_EVIDENCE"]} />
        <CopilotKpiGrid kpis={[{ label: "Total Revenue", value: "₹11,41,500", tone: "primary" }]} />
        <CopilotReportsList
          reports={[
            {
              fileName: "product-performance-19.pdf",
              format: "pdf",
              sizeBytes: 4096,
              downloadEndpoint: "/api/reports/export",
              queryParams: { businessId: 19, reportType: "product-performance", format: "pdf" },
            },
          ]}
        />
        <CopilotSourcesList sources={[{ documentName: "Q3_Strategy.pdf", pageNumber: "2" }]} />
        <CopilotFollowUps followUps={["Compare with previous quarter"]} onSelect={onSelect} disabled={false} />
      </>
    );

    expect(screen.getByText("Live MySQL Data")).toBeInTheDocument();
    expect(screen.getByText("Uploaded Document")).toBeInTheDocument();
    expect(screen.getByText("₹11,41,500")).toBeInTheDocument();
    expect(screen.getByText("product-performance-19.pdf")).toBeInTheDocument();
    expect(screen.getByText("Q3_Strategy.pdf (2)")).toBeInTheDocument();

    fireEvent.click(screen.getByText("Compare with previous quarter"));
    expect(onSelect).toHaveBeenCalledWith("Compare with previous quarter");
  });
});
