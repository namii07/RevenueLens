const KEYWORDS = {
  javascript: new Set([
    "const", "let", "var", "function", "return", "if", "else", "for", "while",
    "switch", "case", "break", "default", "import", "from", "export", "async",
    "await", "try", "catch", "finally", "throw", "new", "class", "extends",
    "true", "false", "null", "undefined", "typeof", "of", "in",
  ]),
  java: new Set([
    "public", "private", "protected", "class", "interface", "enum", "record",
    "extends", "implements", "static", "final", "void", "return", "if", "else",
    "for", "while", "switch", "case", "break", "try", "catch", "finally",
    "throw", "throws", "new", "import", "package", "true", "false", "null",
    "var", "this", "super", "boolean", "int", "long", "double", "String",
  ]),
  python: new Set([
    "def", "class", "return", "if", "elif", "else", "for", "while", "break",
    "continue", "import", "from", "as", "with", "try", "except", "finally",
    "raise", "pass", "yield", "lambda", "async", "await", "True", "False",
    "None", "and", "or", "not", "in", "is",
  ]),
  sql: new Set([
    "SELECT", "FROM", "WHERE", "JOIN", "INNER", "LEFT", "RIGHT", "ON", "GROUP",
    "BY", "ORDER", "ASC", "DESC", "HAVING", "LIMIT", "INSERT", "INTO", "VALUES",
    "UPDATE", "SET", "DELETE", "CREATE", "TABLE", "ALTER", "INDEX", "AS",
    "AND", "OR", "NOT", "NULL", "COUNT", "SUM", "AVG", "DISTINCT",
    "select", "from", "where", "join", "group", "by", "order", "as", "and", "or",
  ]),
};

function resolveLanguageFamily(language = "") {
  const norm = String(language || "").trim().toLowerCase();
  if (["js", "jsx", "ts", "tsx", "javascript", "typescript"].includes(norm)) return "javascript";
  if (norm === "java") return "java";
  if (["py", "python"].includes(norm)) return "python";
  if (["sql", "mysql", "postgres", "postgresql"].includes(norm)) return "sql";
  if (["json"].includes(norm)) return "json";
  if (["sh", "bash", "zsh", "powershell", "ps1"].includes(norm)) return "shell";
  return "plain";
}

/**
 * Lightweight, safe code line tokenizer returning { type, text } segments
 * without using dangerouslySetInnerHTML.
 */
export function tokenizeCodeLine(line = "", language = "") {
  const family = resolveLanguageFamily(language);
  const text = String(line ?? "");
  if (!text) return [{ type: "plain", text: "" }];

  const commentPrefix =
    family === "python" || family === "shell"
      ? "#"
      : family === "sql"
      ? "--"
      : family === "javascript" || family === "java"
      ? "//"
      : null;

  const kwSet = KEYWORDS[family] || null;
  const tokens = [];
  let i = 0;

  while (i < text.length) {
    // Line comment
    if (commentPrefix && text.startsWith(commentPrefix, i)) {
      tokens.push({ type: "comment", text: text.slice(i) });
      break;
    }

    // String literal ('...' or "..." or `...`)
    const ch = text[i];
    if (ch === '"' || ch === "'" || ch === "`") {
      let end = i + 1;
      while (end < text.length) {
        if (text[end] === "\\" && end + 1 < text.length) {
          end += 2;
          continue;
        }
        if (text[end] === ch) {
          end += 1;
          break;
        }
        end += 1;
      }
      tokens.push({ type: "string", text: text.slice(i, end) });
      i = end;
      continue;
    }

    // Numbers
    if (/[0-9]/.test(ch) && (i === 0 || !/[A-Za-z0-9_]/.test(text[i - 1]))) {
      let end = i + 1;
      while (end < text.length && /[0-9._]/.test(text[end])) end += 1;
      tokens.push({ type: "number", text: text.slice(i, end) });
      i = end;
      continue;
    }

    // Identifiers / Keywords
    if (/[A-Za-z_]/.test(ch)) {
      let end = i + 1;
      while (end < text.length && /[A-Za-z0-9_]/.test(text[end])) end += 1;
      const word = text.slice(i, end);
      if (family === "json" && (word === "true" || word === "false" || word === "null")) {
        tokens.push({ type: "keyword", text: word });
      } else if (kwSet && kwSet.has(word)) {
        tokens.push({ type: "keyword", text: word });
      } else {
        tokens.push({ type: "plain", text: word });
      }
      i = end;
      continue;
    }

    // Other punctuation / whitespace run
    let end = i + 1;
    while (
      end < text.length &&
      !/[A-Za-z0-9_"'`]/.test(text[end]) &&
      !(commentPrefix && text.startsWith(commentPrefix, end))
    ) {
      end += 1;
    }
    tokens.push({ type: "plain", text: text.slice(i, end) });
    i = end;
  }

  return tokens;
}

export function extractCopilotErrorMessage(error) {
  if (!error) return "Something went wrong while contacting RevenueLens Copilot.";
  const status = error.response?.status;
  const serverMsg = error.response?.data?.message || error.response?.data?.detail || error.response?.data?.error;

  if (status === 401) {
    return "Your session has expired. Please sign in again.";
  }
  if (status === 429) {
    return serverMsg || "AI rate limit reached. Please wait a moment and try again.";
  }
  if (status === 503 || status === 504) {
    return serverMsg || "RevenueLens Copilot AI service is temporarily unavailable. Please try again shortly.";
  }
  if (serverMsg && typeof serverMsg === "string") {
    return serverMsg;
  }
  return error.message || "Unable to reach RevenueLens Copilot right now.";
}

export function getCopilotStarterPrompts(currentPage = "", businessName = "") {
  const page = String(currentPage || "").toLowerCase();
  const contextual = [];

  if (businessName) {
    if (page.includes("product")) {
      contextual.push({
        label: "Product focus",
        prompt: "Which product should I focus on based on revenue, margin, and stock?",
      });
    } else if (page.includes("customer")) {
      contextual.push({
        label: "At-risk customers",
        prompt: "Which customers are at risk or inactive, and who are my top repeat buyers?",
      });
    } else if (page.includes("transaction")) {
      contextual.push({
        label: "Unusual transactions",
        prompt: "Find unusual transactions, outliers, or elevated cancelled/pending orders.",
      });
    } else if (page.includes("report")) {
      contextual.push({
        label: "Generate product report",
        prompt: "Create a downloadable PDF report of my top-selling products.",
      });
    } else {
      contextual.push({
        label: "Analyze business performance",
        prompt: "Explain my current revenue, profit margin, and key monthly trends.",
      });
    }
    contextual.push({
      label: "Revenue forecast & mixed Q&A",
      prompt: "Explain what profit margin means, calculate mine, and forecast next month's revenue.",
    });
  } else {
    contextual.push(
      {
        label: "Explain Java vs Python",
        prompt: "Explain the practical trade-offs between Java Spring Boot and Python FastAPI for backend services.",
      },
      {
        label: "Debug a React hook",
        prompt: "Show me a clean pattern in JavaScript to debounce search inputs safely in a React hook.",
      }
    );
  }

  return [
    ...contextual,
    {
      label: "Write a client email",
      prompt: "Help me draft a polite, concise follow-up email to an enterprise client after a product demo.",
    },
    {
      label: "Compare docs & metrics",
      prompt: businessName
        ? "Compare any uploaded business reports or targets with my actual database revenue."
        : "Explain neural networks clearly with a practical real-world analogy.",
    },
  ];
}
