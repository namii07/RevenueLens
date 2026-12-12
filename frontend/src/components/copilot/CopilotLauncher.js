import React from "react";
import { useCopilot } from "../../context/CopilotContext";
import CopilotLogo from "./CopilotLogo";
import "./Copilot.css";

function CopilotLauncher() {
  const { mode, openPanel, sending, regenerating } = useCopilot();

  if (mode !== "closed") {
    return null;
  }

  const isBusy = sending || regenerating;

  return (
    <div className="copilot-launcher-wrap">
      <button
        type="button"
        className="copilot-launcher-btn"
        onClick={openPanel}
        aria-label="Ask RevenueLens Copilot"
        title="Ask RevenueLens Copilot"
        data-testid="copilot-launcher"
      >
        <CopilotLogo size={24} variant="light" />
        <span className="copilot-launcher-tooltip" role="tooltip">
          Ask RevenueLens Copilot
        </span>
        {isBusy && <span className="copilot-launcher-busy-dot" aria-hidden="true" />}
      </button>
    </div>
  );
}

export default CopilotLauncher;
