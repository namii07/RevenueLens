import React, { useEffect, useRef, useState } from "react";
import { AlertCircle, Check, Copy, RefreshCw, Sparkles, X } from "lucide-react";
import CopilotLogo from "./CopilotLogo";
import CopilotMarkdown from "./CopilotMarkdown";
import {
  CopilotAgentTraceWrap,
  CopilotChartBlock,
  CopilotDataBadges,
  CopilotFollowUps,
  CopilotKpiGrid,
  CopilotReportsList,
  CopilotSourcesList,
} from "./CopilotRichBlocks";
import { getCopilotStarterPrompts } from "../../utils/codeHighlightUtils";

function formatTime(iso) {
  if (!iso) return "";
  const dt = new Date(iso);
  if (Number.isNaN(dt.getTime())) return "";
  return dt.toLocaleTimeString(undefined, { hour: "2-digit", minute: "2-digit" });
}

function CopilotMessageList({
  messages,
  loadingMessages,
  sending,
  regenerating,
  error,
  lastFailedPrompt,
  onClearError,
  onRetryFailed,
  onRegenerateLast,
  onQuickPrompt,
  isExpanded,
  currentPage,
  activeBusinessName,
  conversationBusinessMismatch,
  conversationBusinessName,
  onStartNewChat,
}) {
  const scrollRef = useRef(null);
  const [copiedId, setCopiedId] = useState(null);
  const starterPrompts = getCopilotStarterPrompts(currentPage, activeBusinessName);

  useEffect(() => {
    const el = scrollRef.current;
    if (!el) return;
    el.scrollTop = el.scrollHeight;
  }, [messages.length, sending, regenerating, loadingMessages]);

  const handleCopyMessage = async (msgId, text) => {
    try {
      await navigator.clipboard.writeText(text || "");
      setCopiedId(msgId);
      setTimeout(() => setCopiedId((prev) => (prev === msgId ? null : prev)), 1800);
    } catch {
      // Clipboard unavailable
    }
  };

  let lastAssistantIdx = -1;
  for (let i = messages.length - 1; i >= 0; i -= 1) {
    if (messages[i]?.role === "assistant") {
      lastAssistantIdx = i;
      break;
    }
  }

  return (
    <div className="copilot-messages-scroll" ref={scrollRef}>
      <div className={`copilot-messages-inner ${isExpanded ? "is-expanded" : ""}`}>
        {conversationBusinessMismatch && (
          <div className="copilot-mismatch-banner" role="status">
            <span>
              Viewing history created under <strong>{conversationBusinessName}</strong>.
              Sending a new message will start a fresh chat for{" "}
              <strong>{activeBusinessName}</strong> to keep workspace data isolated.
            </span>
            <button type="button" onClick={onStartNewChat}>
              New chat now
            </button>
          </div>
        )}

        {loadingMessages ? (
          <div className="copilot-loading-history">
            <div className="copilot-spinner" />
            <span>Loading conversation history...</span>
          </div>
        ) : messages.length === 0 ? (
          <div className="copilot-welcome">
            <div className="copilot-welcome-badge">
              <CopilotLogo size={26} variant="dark" />
            </div>
            <h3>Ask RevenueLens Copilot</h3>
            <p>
              {activeBusinessName
                ? `Connected to ${activeBusinessName} analytics, uploaded documents, forecasting, and general AI.`
                : "Your general-purpose AI assistant inside RevenueLens. Select a business anytime to unlock live BI insights."}
            </p>
            <div className="copilot-starter-grid">
              {starterPrompts.map((item) => (
                <button
                  key={item.label}
                  type="button"
                  className="copilot-starter-card"
                  onClick={() => onQuickPrompt(item.prompt)}
                  disabled={sending || regenerating}
                >
                  <span className="copilot-starter-title">
                    <Sparkles size={13} />
                    {item.label}
                  </span>
                  <span className="copilot-starter-desc">{item.prompt}</span>
                </button>
              ))}
            </div>
          </div>
        ) : (
          <div className="copilot-message-stack">
            {messages.map((msg, idx) => {
              const isUser = msg.role === "user";
              const isLastAssistant = !isUser && idx === lastAssistantIdx;
              const isCopied = copiedId === msg.id;
              const visuals = msg.visuals || {};

              return (
                <div
                  key={msg.id || `msg-${idx}`}
                  className={`copilot-msg-row ${isUser ? "is-user" : "is-assistant"}`}
                >
                  {!isUser && (
                    <div className="copilot-msg-avatar" aria-hidden="true">
                      <CopilotLogo size={16} variant="light" />
                    </div>
                  )}

                  <div className={`copilot-msg-bubble ${isUser ? "is-user" : "is-assistant"}`}>
                    {!isUser && <CopilotDataBadges badges={msg.dataBadges} />}

                    {!isUser && <CopilotKpiGrid kpis={visuals.kpis} />}

                    {isUser ? (
                      <div className="copilot-user-text">{msg.content}</div>
                    ) : (
                      <CopilotMarkdown content={msg.content} />
                    )}

                    {!isUser && <CopilotChartBlock chart={visuals.chart} />}
                    {!isUser && <CopilotReportsList reports={visuals.reports} />}
                    {!isUser && <CopilotSourcesList sources={msg.sources} />}
                    {!isUser && (
                      <CopilotAgentTraceWrap trace={msg.trace} route={msg.route} />
                    )}
                    {!isUser && isLastAssistant && (
                      <CopilotFollowUps
                        followUps={visuals.followUps}
                        onSelect={onQuickPrompt}
                        disabled={sending || regenerating}
                      />
                    )}

                    <div className="copilot-msg-footer">
                      <span className="copilot-msg-time">{formatTime(msg.createdAt)}</span>
                      {!isUser && (
                        <div className="copilot-msg-actions">
                          <button
                            type="button"
                            className="copilot-msg-action-btn"
                            onClick={() => handleCopyMessage(msg.id, msg.content)}
                            title="Copy response"
                          >
                            {isCopied ? <Check size={13} /> : <Copy size={13} />}
                            <span>{isCopied ? "Copied" : "Copy"}</span>
                          </button>

                          {isLastAssistant && !conversationBusinessMismatch && (
                            <button
                              type="button"
                              className="copilot-msg-action-btn"
                              onClick={onRegenerateLast}
                              disabled={sending || regenerating}
                              title="Regenerate response"
                            >
                              <RefreshCw
                                size={13}
                                className={regenerating ? "copilot-spin-icon" : ""}
                              />
                              <span>Regenerate</span>
                            </button>
                          )}
                        </div>
                      )}
                    </div>
                  </div>
                </div>
              );
            })}

            {(sending || regenerating) && (
              <div className="copilot-msg-row is-assistant">
                <div className="copilot-msg-avatar" aria-hidden="true">
                  <CopilotLogo size={16} variant="light" />
                </div>
                <div className="copilot-msg-bubble is-assistant is-thinking">
                  <div className="copilot-typing-dots" aria-label="Copilot is thinking">
                    <span />
                    <span />
                    <span />
                  </div>
                  <span className="copilot-thinking-label">
                    {regenerating ? "Regenerating response..." : "Analyzing & thinking..."}
                  </span>
                </div>
              </div>
            )}
          </div>
        )}

        {error && (
          <div className="copilot-error-banner" role="alert">
            <AlertCircle size={16} className="copilot-error-icon" />
            <span className="copilot-error-text">{error}</span>
            <div className="copilot-error-actions">
              {lastFailedPrompt && (
                <button
                  type="button"
                  className="copilot-error-retry"
                  onClick={onRetryFailed}
                  disabled={sending || regenerating}
                >
                  Retry
                </button>
              )}
              <button
                type="button"
                className="copilot-error-close"
                onClick={onClearError}
                aria-label="Dismiss error"
              >
                <X size={14} />
              </button>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}

export default CopilotMessageList;
