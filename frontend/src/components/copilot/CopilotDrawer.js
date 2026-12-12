import React, { useEffect, useRef, useState } from "react";
import {
  Maximize2,
  Minimize2,
  Minus,
  PanelLeft,
  Plus,
  X,
} from "lucide-react";
import {
  COPILOT_MAX_WIDTH,
  COPILOT_MIN_WIDTH,
  useCopilot,
} from "../../context/CopilotContext";
import CopilotLogo from "./CopilotLogo";
import CopilotSidebar from "./CopilotSidebar";
import CopilotPulseBar from "./CopilotPulseBar";
import CopilotMessageList from "./CopilotMessageList";
import CopilotComposer from "./CopilotComposer";
import "./Copilot.css";

function CopilotDrawer() {
  const {
    mode,
    panelWidth,
    conversations,
    activeConversation,
    activeConversationId,
    conversationBusinessMismatch,
    conversationBusinessName,
    messages,
    draft,
    searchQuery,
    pulse,
    visiblePulseInsights,
    pulseLoading,
    loadingConversations,
    loadingMessages,
    sending,
    regenerating,
    error,
    lastFailedPrompt,
    activeBusiness,
    currentPage,
    closeCopilot,
    openPanel,
    toggleExpanded,
    setPanelWidth,
    startNewChat,
    selectConversation,
    renameConversation,
    deleteConversation,
    sendMessage,
    regenerateLast,
    retryLastFailed,
    setDraft,
    setSearchQuery,
    refreshPulse,
    dismissPulseInsight,
    clearError,
  } = useCopilot();

  const [mobileSidebarOpen, setMobileSidebarOpen] = useState(false);
  const [resizing, setResizing] = useState(false);
  const dragStateRef = useRef({ active: false });

  useEffect(() => {
    if (mode !== "expanded") {
      setMobileSidebarOpen(false);
    }
  }, [mode]);

  useEffect(() => {
    const handleMouseMove = (event) => {
      if (!dragStateRef.current.active) return;
      const nextWidth = window.innerWidth - event.clientX;
      const clamped = Math.max(
        COPILOT_MIN_WIDTH,
        Math.min(COPILOT_MAX_WIDTH, nextWidth)
      );
      setPanelWidth(clamped);
    };

    const handleMouseUp = () => {
      if (dragStateRef.current.active) {
        dragStateRef.current.active = false;
        setResizing(false);
        document.body.style.userSelect = "";
      }
    };

    window.addEventListener("mousemove", handleMouseMove);
    window.addEventListener("mouseup", handleMouseUp);
    return () => {
      window.removeEventListener("mousemove", handleMouseMove);
      window.removeEventListener("mouseup", handleMouseUp);
      document.body.style.userSelect = "";
    };
  }, [setPanelWidth]);

  if (mode === "closed") {
    return null;
  }

  const isExpanded = mode === "expanded";
  const isBusy = sending || regenerating;

  const startResize = (event) => {
    event.preventDefault();
    dragStateRef.current.active = true;
    setResizing(true);
    document.body.style.userSelect = "none";
  };

  return (
    <>
      {isExpanded && (
        <div
          className="copilot-backdrop"
          onClick={openPanel}
          aria-hidden="true"
        />
      )}

      <section
        className={`copilot-container ${isExpanded ? "is-expanded" : "is-panel"} ${
          resizing ? "is-resizing" : ""
        }`}
        style={!isExpanded ? { width: `${panelWidth}px` } : undefined}
        aria-label="RevenueLens Copilot"
        data-testid="copilot-container"
      >
        {!isExpanded && (
          <div
            className="copilot-resize-handle"
            onMouseDown={startResize}
            role="separator"
            aria-orientation="vertical"
            aria-label="Resize Copilot panel"
            title="Drag to resize"
          />
        )}

        {isExpanded && (
          <CopilotSidebar
            conversations={conversations}
            activeConversationId={activeConversationId}
            searchQuery={searchQuery}
            loadingConversations={loadingConversations}
            onSearchChange={setSearchQuery}
            onNewChat={startNewChat}
            onSelectConversation={selectConversation}
            onRenameConversation={renameConversation}
            onDeleteConversation={deleteConversation}
            mobileOpen={mobileSidebarOpen}
            onCloseMobile={() => setMobileSidebarOpen(false)}
          />
        )}

        <div className="copilot-main">
          <header className="copilot-header">
            <div className="copilot-header-left">
              {isExpanded && (
                <button
                  type="button"
                  className="copilot-icon-btn copilot-mobile-sidebar-toggle"
                  onClick={() => setMobileSidebarOpen((v) => !v)}
                  title="Toggle conversation history"
                  aria-label="Toggle conversation history"
                >
                  <PanelLeft size={16} />
                </button>
              )}

              <div className="copilot-header-brand">
                <div className="copilot-header-logo">
                  <CopilotLogo size={18} variant="light" />
                </div>
                <div className="copilot-header-titles">
                  <div className="copilot-header-name-row">
                    <h2>RevenueLens Copilot</h2>
                    <span
                      className={`copilot-status-pill ${
                        isBusy ? "is-busy" : "is-online"
                      }`}
                    >
                      <span className="copilot-status-dot" />
                      {isBusy ? "Thinking" : "Online"}
                    </span>
                  </div>
                  <div className="copilot-header-sub">
                    {activeConversation?.title || "Intelligent BI & AI Assistant"}
                    {activeBusiness?.name ? ` • ${activeBusiness.name}` : ""}
                  </div>
                </div>
              </div>
            </div>

            <div className="copilot-header-actions">
              <button
                type="button"
                className="copilot-icon-btn"
                onClick={startNewChat}
                title="New chat"
                aria-label="New chat"
              >
                <Plus size={16} />
              </button>

              <button
                type="button"
                className="copilot-icon-btn"
                onClick={toggleExpanded}
                title={isExpanded ? "Return to docked panel" : "Expand workspace"}
                aria-label={isExpanded ? "Return to docked panel" : "Expand workspace"}
              >
                {isExpanded ? <Minimize2 size={15} /> : <Maximize2 size={15} />}
              </button>

              {!isExpanded && (
                <button
                  type="button"
                  className="copilot-icon-btn"
                  onClick={closeCopilot}
                  title="Minimize"
                  aria-label="Minimize Copilot"
                >
                  <Minus size={16} />
                </button>
              )}

              <button
                type="button"
                className="copilot-icon-btn"
                onClick={closeCopilot}
                title="Close Copilot"
                aria-label="Close Copilot"
              >
                <X size={16} />
              </button>
            </div>
          </header>

          <CopilotPulseBar
            pulse={pulse}
            insights={visiblePulseInsights}
            loading={pulseLoading}
            activeBusinessName={activeBusiness?.name}
            onRefresh={refreshPulse}
            onDismiss={dismissPulseInsight}
            onAskFollowUp={(prompt) => sendMessage(prompt)}
            disabled={isBusy}
          />

          <CopilotMessageList
            messages={messages}
            loadingMessages={loadingMessages}
            sending={sending}
            regenerating={regenerating}
            error={error}
            lastFailedPrompt={lastFailedPrompt}
            onClearError={clearError}
            onRetryFailed={retryLastFailed}
            onRegenerateLast={regenerateLast}
            onQuickPrompt={(prompt) => sendMessage(prompt)}
            isExpanded={isExpanded}
            currentPage={currentPage}
            activeBusinessName={activeBusiness?.name}
            conversationBusinessMismatch={conversationBusinessMismatch}
            conversationBusinessName={conversationBusinessName}
            onStartNewChat={startNewChat}
          />

          <CopilotComposer
            draft={draft}
            onChange={setDraft}
            onSend={() => sendMessage()}
            disabled={isBusy}
            isExpanded={isExpanded}
          />
        </div>
      </section>
    </>
  );
}

export default CopilotDrawer;
