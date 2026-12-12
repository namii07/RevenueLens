import React, { useState } from "react";
import {
  BarChart,
  Bar,
  LineChart,
  Line,
  XAxis,
  YAxis,
  CartesianGrid,
  Tooltip,
  ResponsiveContainer,
} from "recharts";
import {
  Activity,
  BookOpen,
  Database,
  Download,
  FileSpreadsheet,
  FileText,
  Sparkles,
  TrendingUp,
} from "lucide-react";
import AgentTrace from "../common/AgentTrace";
import copilotService from "../../services/copilotService";

const BADGE_META = {
  GENERAL_KNOWLEDGE: { label: "General AI", icon: Sparkles, cls: "is-general" },
  LIVE_DATABASE: { label: "Live MySQL Data", icon: Database, cls: "is-db" },
  FORECAST_MODEL: { label: "Forecast Model (OLS)", icon: TrendingUp, cls: "is-forecast" },
  DOCUMENT_EVIDENCE: { label: "Uploaded Document", icon: BookOpen, cls: "is-doc" },
  ACTION_REPORT: { label: "Action / Report", icon: FileSpreadsheet, cls: "is-action" },
};

function formatInrTick(val) {
  const num = Number(val || 0);
  if (Math.abs(num) >= 100000) return `₹${(num / 100000).toFixed(1)}L`;
  if (Math.abs(num) >= 1000) return `₹${(num / 1000).toFixed(0)}k`;
  return `₹${num}`;
}

export function CopilotDataBadges({ badges = [] }) {
  if (!Array.isArray(badges) || badges.length === 0) return null;

  return (
    <div className="copilot-data-badges">
      {badges.map((key) => {
        const meta = BADGE_META[key];
        if (!meta) return null;
        const Icon = meta.icon;
        return (
          <span key={key} className={`copilot-data-badge ${meta.cls}`}>
            <Icon size={11} />
            <span>{meta.label}</span>
          </span>
        );
      })}
    </div>
  );
}

export function CopilotKpiGrid({ kpis = [] }) {
  if (!Array.isArray(kpis) || kpis.length === 0) return null;

  return (
    <div className="copilot-kpi-grid">
      {kpis.map((item, idx) => (
        <div key={idx} className={`copilot-kpi-card is-${item.tone || "neutral"}`}>
          <span className="copilot-kpi-label">{item.label}</span>
          <strong className="copilot-kpi-value">{item.value}</strong>
        </div>
      ))}
    </div>
  );
}

export function CopilotChartBlock({ chart }) {
  if (!chart || !Array.isArray(chart.series) || chart.series.length === 0) {
    return null;
  }

  const isLine = chart.type === "line";

  return (
    <div className="copilot-chart-card">
      <div className="copilot-chart-header">
        <Activity size={13} />
        <span>{chart.title || "Visual Breakdown"}</span>
      </div>
      <div className="copilot-chart-body">
        <ResponsiveContainer width="100%" height={190}>
          {isLine ? (
            <LineChart data={chart.series} margin={{ top: 8, right: 12, left: 0, bottom: 0 }}>
              <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
              <XAxis dataKey={chart.xKey || "name"} tick={{ fontSize: 11, fill: "#647c8e" }} />
              <YAxis tickFormatter={formatInrTick} tick={{ fontSize: 11, fill: "#647c8e" }} width={58} />
              <Tooltip
                formatter={(val) => [`₹${Number(val).toLocaleString("en-IN")}`, ""]}
                contentStyle={{ fontSize: "12px", borderRadius: "8px", border: "1px solid #dce4ea" }}
              />
              <Line
                type="monotone"
                dataKey={chart.yKey || "value"}
                name="Actual"
                stroke="#172b3a"
                strokeWidth={2.2}
                dot={{ r: 3 }}
                connectNulls={false}
              />
              {chart.forecastKey && (
                <Line
                  type="monotone"
                  dataKey={chart.forecastKey}
                  name="Projected Forecast"
                  stroke="#0891b2"
                  strokeWidth={2.2}
                  strokeDasharray="5 4"
                  dot={{ r: 3 }}
                />
              )}
            </LineChart>
          ) : (
            <BarChart data={chart.series} margin={{ top: 8, right: 12, left: 0, bottom: 0 }}>
              <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
              <XAxis dataKey={chart.xKey || "name"} tick={{ fontSize: 11, fill: "#647c8e" }} />
              <YAxis tickFormatter={formatInrTick} tick={{ fontSize: 11, fill: "#647c8e" }} width={58} />
              <Tooltip
                formatter={(val) => [`₹${Number(val).toLocaleString("en-IN")}`, "Revenue"]}
                contentStyle={{ fontSize: "12px", borderRadius: "8px", border: "1px solid #dce4ea" }}
              />
              <Bar dataKey={chart.yKey || "value"} fill="#0891b2" radius={[5, 5, 0, 0]} />
            </BarChart>
          )}
        </ResponsiveContainer>
      </div>
    </div>
  );
}

export function CopilotReportsList({ reports = [] }) {
  const [downloadingName, setDownloadingName] = useState(null);
  const [downloadErr, setDownloadErr] = useState("");

  if (!Array.isArray(reports) || reports.length === 0) return null;

  const handleDownload = async (report) => {
    setDownloadErr("");
    setDownloadingName(report.fileName);
    try {
      await copilotService.downloadReport(report);
    } catch {
      setDownloadErr("Could not download report right now. Please try from Reports.");
    } finally {
      setDownloadingName(null);
    }
  };

  return (
    <div className="copilot-reports-list">
      {reports.map((rep, idx) => (
        <div key={`${rep.fileName}-${idx}`} className="copilot-report-card">
          <div className="copilot-report-info">
            <FileSpreadsheet size={16} className="copilot-report-icon" />
            <div>
              <div className="copilot-report-name">{rep.fileName}</div>
              <div className="copilot-report-meta">
                {String(rep.format || "").toUpperCase()} •{" "}
                {rep.sizeBytes ? `${Math.max(1, Math.round(rep.sizeBytes / 1024))} KB` : "Ready"}
              </div>
            </div>
          </div>
          <button
            type="button"
            className="copilot-report-dl-btn"
            onClick={() => handleDownload(rep)}
            disabled={downloadingName === rep.fileName}
          >
            <Download size={13} />
            <span>{downloadingName === rep.fileName ? "Saving..." : "Download"}</span>
          </button>
        </div>
      ))}
      {downloadErr && <div className="copilot-report-err">{downloadErr}</div>}
    </div>
  );
}

export function CopilotSourcesList({ sources = [] }) {
  if (!Array.isArray(sources) || sources.length === 0) return null;

  return (
    <div className="copilot-sources-strip">
      <span className="copilot-sources-heading">Sources:</span>
      <div className="copilot-sources-chips">
        {sources.map((src, idx) => (
          <span key={idx} className="copilot-source-chip">
            <FileText size={11} />
            <span>
              {src.documentName}
              {src.pageNumber ? ` (${src.pageNumber})` : ""}
            </span>
          </span>
        ))}
      </div>
    </div>
  );
}

export function CopilotFollowUps({ followUps = [], onSelect, disabled }) {
  if (!Array.isArray(followUps) || followUps.length === 0) return null;

  return (
    <div className="copilot-followups">
      {followUps.map((q, idx) => (
        <button
          key={idx}
          type="button"
          className="copilot-followup-chip"
          onClick={() => onSelect && onSelect(q)}
          disabled={disabled}
        >
          {q}
        </button>
      ))}
    </div>
  );
}

export function CopilotAgentTraceWrap({ trace, route }) {
  if (!Array.isArray(trace) || trace.length === 0) return null;
  return (
    <div className="copilot-trace-wrap">
      <AgentTrace trace={trace} intent={route} executionStatus="COMPLETED" />
    </div>
  );
}
