import React, { useState } from "react";
import ReactMarkdown from "react-markdown";
import remarkGfm from "remark-gfm";
import { Check, Copy } from "lucide-react";
import { normalizeMarkdownText } from "../../utils/markdownUtils";
import { tokenizeCodeLine } from "../../utils/codeHighlightUtils";

function CodeBlock({ language, code }) {
  const [copied, setCopied] = useState(false);

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(code);
      setCopied(true);
      setTimeout(() => setCopied(false), 1800);
    } catch {
      // Clipboard API unavailable in restricted contexts
    }
  };

  const lines = String(code || "").replace(/\n$/, "").split("\n");

  return (
    <div className="copilot-code-block">
      <div className="copilot-code-header">
        <span className="copilot-code-lang">{language || "code"}</span>
        <button
          type="button"
          className="copilot-code-copy-btn"
          onClick={handleCopy}
          aria-label="Copy code block"
        >
          {copied ? <Check size={13} /> : <Copy size={13} />}
          <span>{copied ? "Copied" : "Copy"}</span>
        </button>
      </div>
      <pre className="copilot-code-pre">
        <code>
          {lines.map((line, lineIdx) => {
            const tokens = tokenizeCodeLine(line, language);
            return (
              <span key={lineIdx} className="copilot-code-line">
                {tokens.map((tok, tokIdx) => (
                  <span key={tokIdx} className={`copilot-tok-${tok.type}`}>
                    {tok.text}
                  </span>
                ))}
                {lineIdx < lines.length - 1 ? "\n" : ""}
              </span>
            );
          })}
        </code>
      </pre>
    </div>
  );
}

function CopilotMarkdown({ content }) {
  const normalized = normalizeMarkdownText(content);
  if (!normalized) return null;

  return (
    <div className="copilot-markdown">
      <ReactMarkdown
        remarkPlugins={[remarkGfm]}
        components={{
          pre: ({ children }) => <>{children}</>,
          code: ({ className, children, ...props }) => {
            const match = /language-([\w-]+)/.exec(className || "");
            const rawText = String(children ?? "");
            const isBlock = Boolean(match) || rawText.includes("\n");
            if (isBlock) {
              return <CodeBlock language={match ? match[1] : ""} code={rawText} />;
            }
            return (
              <code className="copilot-inline-code" {...props}>
                {children}
              </code>
            );
          },
          table: ({ node, ...props }) => (
            <div className="copilot-table-wrap">
              <table {...props} />
            </div>
          ),
          a: ({ node, children, href, ...props }) => {
            const safeHref =
              typeof href === "string" && /^https?:\/\//i.test(href)
                ? href
                : undefined;
            if (!safeHref) return <span>{children}</span>;
            return (
              <a
                href={safeHref}
                target="_blank"
                rel="noopener noreferrer"
                {...props}
              >
                {children}
              </a>
            );
          },
        }}
      >
        {normalized}
      </ReactMarkdown>
    </div>
  );
}

export default CopilotMarkdown;
