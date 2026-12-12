import React, { useEffect, useRef } from "react";
import { ArrowUp } from "lucide-react";

const MAX_MESSAGE_LENGTH = 8000;

function CopilotComposer({ draft, onChange, onSend, disabled, isExpanded }) {
  const textareaRef = useRef(null);

  useEffect(() => {
    const el = textareaRef.current;
    if (!el) return;
    el.style.height = "auto";
    const maxHeight = isExpanded ? 180 : 140;
    el.style.height = `${Math.min(el.scrollHeight, maxHeight)}px`;
  }, [draft, isExpanded]);

  const handleKeyDown = (event) => {
    if (event.key === "Enter" && !event.shiftKey && !event.nativeEvent?.isComposing) {
      event.preventDefault();
      if (!disabled && draft.trim()) {
        onSend();
      }
    }
  };

  const canSend = !disabled && draft.trim().length > 0 && draft.length <= MAX_MESSAGE_LENGTH;

  return (
    <div className={`copilot-composer-wrap ${isExpanded ? "is-expanded" : ""}`}>
      <div className="copilot-composer-box">
        <textarea
          ref={textareaRef}
          rows={1}
          value={draft}
          onChange={(e) => onChange(e.target.value)}
          onKeyDown={handleKeyDown}
          placeholder="Ask anything... (Enter to send, Shift+Enter for new line)"
          aria-label="Ask RevenueLens Copilot"
          maxLength={MAX_MESSAGE_LENGTH}
          disabled={disabled}
          className="copilot-composer-input"
        />
        <button
          type="button"
          className="copilot-composer-send"
          onClick={() => canSend && onSend()}
          disabled={!canSend}
          aria-label="Send message"
          title="Send message"
        >
          <ArrowUp size={16} strokeWidth={2.3} />
        </button>
      </div>
      <div className="copilot-composer-meta">
        <span>Enter to send, Shift+Enter for new line</span>
        {draft.length > 6500 && (
          <span className={draft.length >= MAX_MESSAGE_LENGTH ? "is-limit" : ""}>
            {draft.length}/{MAX_MESSAGE_LENGTH}
          </span>
        )}
      </div>
    </div>
  );
}

export default CopilotComposer;
