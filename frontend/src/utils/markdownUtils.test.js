import {
  extractTrailingSourcesSection,
  normalizeMarkdownText,
} from "./markdownUtils";

describe("markdownUtils formatting and sources extraction", () => {
  test("decodes &#x20; and common entities while unescaping escaped markdown punctuation", () => {
    const raw =
      "###&#x20;Revenue Summary\n\n\\*\\*Total Revenue:\\*\\* &#x20;₹12,91,500\n\n\\* Item one\n1\\. First ranked item";
    const cleaned = normalizeMarkdownText(raw);

    expect(cleaned).not.toContain("&#x20;");
    expect(cleaned).not.toContain("\\*");
    expect(cleaned).not.toContain("1\\.");
    expect(cleaned).toContain("### Revenue Summary");
    expect(cleaned).toContain("**Total Revenue:** ₹12,91,500");
    expect(cleaned).toContain("* Item one");
    expect(cleaned).toContain("1. First ranked item");
  });

  test("preserves code spans untouched while cleaning prose", () => {
    const raw = "Run `\\*keep_escaped\\*` and check \\*\\*Revenue\\*\\*";
    const cleaned = normalizeMarkdownText(raw);
    expect(cleaned).toBe("Run `\\*keep_escaped\\*` and check **Revenue**");
  });

  test("separates trailing Sources section cleanly without affecting prose", () => {
    const raw = [
      "## Executive Summary&#x20;",
      "",
      "The primary sources of growth were Laptops and Smartphones.",
      "",
      "**Sources:**",
      "- Q3_Report.pdf (Page 2)",
      "- Sales_Guide.docx · Page 4",
    ].join("\n");

    const { body, extractedSources } = extractTrailingSourcesSection(raw);
    expect(body).toContain("primary sources of growth");
    expect(body).not.toContain("**Sources:**");
    expect(extractedSources).toEqual([
      { documentName: "Q3_Report.pdf", pageNumber: "2" },
      { documentName: "Sales_Guide.docx", pageNumber: "4" },
    ]);
  });

  test("preserves plain text answers cleanly", () => {
    const plain =
      "For NovaTech Electronics (All Time), your Average Order Value is ₹1,19,590.91.";
    expect(normalizeMarkdownText(plain)).toBe(plain);
    expect(extractTrailingSourcesSection(plain)).toEqual({
      body: plain,
      extractedSources: [],
    });
  });
});
