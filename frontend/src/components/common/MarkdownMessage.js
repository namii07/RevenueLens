import React from "react";
import ReactMarkdown from "react-markdown";
import remarkGfm from "remark-gfm";
import { normalizeMarkdownText } from "../../utils/markdownUtils";

function MarkdownMessage({ content }) {
  const normalized = normalizeMarkdownText(content);

  if (!normalized) {
    return null;
  }

  return (
    <div className="ai-markdown">
      <ReactMarkdown
        remarkPlugins={[remarkGfm]}
        components={{
          table: ({ node, ...props }) => (
            <div className="ai-markdown-table-wrap">
              <table {...props} />
            </div>
          ),
          a: ({ node, children, href, ...props }) => {
            const safeHref =
              typeof href === "string" && /^https?:\/\//i.test(href)
                ? href
                : undefined;
            if (!safeHref) {
              return <span>{children}</span>;
            }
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

export default MarkdownMessage;
