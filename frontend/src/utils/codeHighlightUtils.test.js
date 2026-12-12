import {
  extractCopilotErrorMessage,
  getCopilotStarterPrompts,
  tokenizeCodeLine,
} from "./codeHighlightUtils";

describe("codeHighlightUtils", () => {
  test("tokenizes Java keywords, strings, numbers and comments cleanly", () => {
    const tokens = tokenizeCodeLine('public int count = 42; // items', "java");
    expect(tokens.some((t) => t.type === "keyword" && t.text === "public")).toBe(true);
    expect(tokens.some((t) => t.type === "number" && t.text === "42")).toBe(true);
    expect(tokens.some((t) => t.type === "comment" && t.text === "// items")).toBe(true);
  });

  test("tokenizes Python strings and keywords without dropping characters", () => {
    const line = "def greet(name): return 'hello'";
    const tokens = tokenizeCodeLine(line, "python");
    expect(tokens.map((t) => t.text).join("")).toBe(line);
    expect(tokens.some((t) => t.type === "keyword" && t.text === "def")).toBe(true);
    expect(tokens.some((t) => t.type === "string" && t.text === "'hello'")).toBe(true);
  });

  test("extracts user-friendly Copilot errors and returns starter prompts", () => {
    expect(
      extractCopilotErrorMessage({ response: { status: 429, data: { message: "Rate limit" } } })
    ).toBe("Rate limit");
    expect(extractCopilotErrorMessage({ response: { status: 401 } })).toContain("expired");
    expect(getCopilotStarterPrompts().length).toBeGreaterThanOrEqual(4);
  });
});
