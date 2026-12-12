import React from "react";

/**
 * Custom geometric emblem for RevenueLens Copilot.
 * Combines an optical precision ring with a subtle AI spark core.
 */
function CopilotLogo({ size = 22, variant = "light" }) {
  const ringStroke = variant === "dark" ? "#172B3A" : "#FFFFFF";
  const accentColor = variant === "dark" ? "#0891B2" : "#38BDF8";

  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 28 28"
      fill="none"
      xmlns="http://www.w3.org/2000/svg"
      aria-hidden="true"
      className="copilot-logo-svg"
    >
      <circle
        cx="13"
        cy="14"
        r="9"
        stroke={ringStroke}
        strokeWidth="2.1"
        strokeLinecap="round"
        strokeDasharray="44 12"
      />
      <path
        d="M13 8.2L14.5 12.5L18.8 14L14.5 15.5L13 19.8L11.5 15.5L7.2 14L11.5 12.5L13 8.2Z"
        fill={accentColor}
      />
      <circle cx="22.5" cy="7.5" r="2.2" fill={accentColor} />
    </svg>
  );
}

export default CopilotLogo;
