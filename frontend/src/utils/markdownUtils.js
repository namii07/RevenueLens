const SAFE_ENTITIES = {
  "&#x20;": " ",
  "&#32;": " ",
  "&nbsp;": " ",
  "&#160;": " ",
  "&#xa0;": " ",
  "&#x09;": "\t",
  "&#9;": "\t",
  "&#x0a;": "\n",
  "&#10;": "\n",
  "&#x0d;": "",
  "&#13;": "",
  "&amp;": "&",
  "&quot;": '"',
  "&#39;": "'",
  "&#x27;": "'",
  "&apos;": "'",
  "&ndash;": "–",
  "&mdash;": "—",
  "&lt;": "<",
  "&gt;": ">",
};

const ENTITY_REGEX = new RegExp(Object.keys(SAFE_ENTITIES).join("|"), "gi");

/**
 * Decodes common HTML entities and unescapes redundant Markdown backslashes
 * outside code blocks so LLM/plain responses render cleanly without raw syntax.
 */
export function normalizeMarkdownText(rawText) {
  if (typeof rawText !== "string") {
    return "";
  }

  let text = rawText.replace(/\r\n?/g, "\n");
  text = text.replace(
    ENTITY_REGEX,
    (match) => SAFE_ENTITIES[match.toLowerCase()] ?? match
  );

  // Split by fenced code blocks and inline code spans so code samples remain untouched
  const segments = text.split(/(```[\s\S]*?```|`[^`\n]+`)/g);
  const cleaned = segments
    .map((segment) => {
      if (!segment || segment.startsWith("`")) {
        return segment;
      }

      let out = segment;
      // Unescape accidentally escaped Markdown punctuation (\*, \_, \#, \-, \|, \[, \], etc.)
      out = out.replace(/\\([*_#+!|>[\]()-])/g, "$1");
      // Unescape escaped numbered list markers such as "1\. Item"
      out = out.replace(/(^|\n)(\s*\d+)\\\.\s+/g, "$1$2. ");
      // Ensure ATX headings have a separating space (e.g. "###Summary" -> "### Summary")
      out = out.replace(/(^|\n)(#{1,6})([^\s#\n])/g, "$1$2 $3");
      // Collapse redundant mid-line multi-spaces introduced by decoded entities while preserving list indentation
      out = out.replace(/([^\n ]) {2,}/g, "$1 ");
      return out;
    })
    .join("");

  return cleaned.replace(/\n{3,}/g, "\n\n").trim();
}

/**
 * Separates a trailing "Sources" block embedded inside Markdown text so sources
 * can be rendered in the dedicated Sources card without duplicating them.
 */
export function extractTrailingSourcesSection(markdownText) {
  const normalized = normalizeMarkdownText(markdownText);
  if (!normalized) {
    return { body: "", extractedSources: [] };
  }

  const lines = normalized.split("\n");
  const headerPattern =
    /^(?:#{1,6}\s*|\*{1,2})?\s*sources?\s*:?\s*(?:\*{1,2})?\s*$/i;

  let headerIdx = -1;
  for (let i = lines.length - 1; i >= 0; i -= 1) {
    if (headerPattern.test(lines[i].trim())) {
      headerIdx = i;
      break;
    }
  }

  if (headerIdx === -1) {
    return { body: normalized, extractedSources: [] };
  }

  const trailingLines = lines
    .slice(headerIdx + 1)
    .map((line) => line.trim())
    .filter(Boolean);

  const looksLikeSourcesList =
    trailingLines.length > 0 &&
    trailingLines.every(
      (line) => /^([-*+]|\d+\.)\s+/.test(line) || trailingLines.length <= 8
    );

  if (!looksLikeSourcesList) {
    return { body: normalized, extractedSources: [] };
  }

  const extractedSources = trailingLines
    .map((line) =>
      line
        .replace(/^([-*+]|\d+\.)\s+/, "")
        .replace(/\*\*/g, "")
        .trim()
    )
    .filter(Boolean)
    .map((entry) => {
      const pageMatch = entry.match(
        /^(.*?)\s*(?:\(|·|,|-)\s*(?:page|pg\.?)\s*(\d+)\)?\s*$/i
      );
      if (pageMatch) {
        return {
          documentName: pageMatch[1].trim(),
          pageNumber: pageMatch[2],
        };
      }
      return {
        documentName: entry,
        pageNumber: "",
      };
    });

  const body = lines.slice(0, headerIdx).join("\n").trim();
  return { body, extractedSources };
}
