import React, { useEffect, useRef, useState } from "react";
import {
  Bot,
  Building2,
  CheckCircle2,
  Clock3,
  Database,
  FileText,
  Send,
  Trash2,
  Upload,
  AlertCircle,
} from "lucide-react";
import { toast } from "react-toastify";

import PageHeader from "../components/layout/PageHeader";
import MarkdownMessage from "../components/common/MarkdownMessage";
import { extractTrailingSourcesSection } from "../utils/markdownUtils";
import aiService from "../services/aiService";
import { useBusiness } from "../context/BusinessContext";
import "./AIAnalyst.css";

const examplePrompts = [
  "What is my total revenue this month?",
  "Which product generated the highest revenue?",
  "Which region performed best?",
  "What is my average order value?",
  "Summarize the uploaded business report.",
];

function AIAnalyst() {
  const fileInputRef = useRef(null);
  const messagesEndRef = useRef(null);

  const {
    businesses,
    activeBusinessId,
    selectBusiness,
  } = useBusiness();
  const businessId = activeBusinessId;
  const [documents, setDocuments] = useState([]);
  const [messages, setMessages] = useState([
    {
      role: "assistant",
      content:
        "Select a business and ask about your live sales analytics or upload PDF, DOCX, or TXT documents to query your knowledge base.",
      sources: [],
    },
  ]);
  const [question, setQuestion] = useState("");
  const [selectedFile, setSelectedFile] = useState(null);
  const [conversationId, setConversationId] = useState(null);
  const [loadingDocuments, setLoadingDocuments] = useState(false);
  const [uploading, setUploading] = useState(false);
  const [sending, setSending] = useState(false);
  const [error, setError] = useState("");

  useEffect(() => {
    if (!businessId) {
      setDocuments([]);
      return;
    }

    setLoadingDocuments(true);
    setError("");
    aiService
      .listDocuments(Number(businessId))
      .then((items) => setDocuments(Array.isArray(items) ? items : []))
      .catch((loadError) =>
        setError(
          loadError.response?.data?.detail ||
            loadError.response?.data?.message ||
            "Unable to load the knowledge base."
        )
      )
      .finally(() => setLoadingDocuments(false));

    setMessages([
      {
        role: "assistant",
        content:
          "AI Analyst is ready. Ask about live business revenue, products, regions, or uploaded business documents.",
        sources: [],
      },
    ]);
    setConversationId(null);
  }, [businessId]);

  useEffect(() => {
    messagesEndRef.current?.scrollIntoView({ behavior: "smooth" });
  }, [messages, sending]);

  const handleUpload = async () => {
    if (!businessId) {
      setError("Select a business before uploading.");
      return;
    }
    if (!selectedFile) {
      setError("Select a PDF, DOCX or TXT file first.");
      return;
    }

    setUploading(true);
    setError("");
    try {
      const uploaded = await aiService.uploadDocument(Number(businessId), selectedFile);
      toast.success(`Indexed ${uploaded.fileName || selectedFile.name} (${uploaded.chunkCount || 0} chunks).`);
      setSelectedFile(null);
      if (fileInputRef.current) fileInputRef.current.value = "";
      const items = await aiService.listDocuments(Number(businessId));
      setDocuments(Array.isArray(items) ? items : []);
    } catch (uploadError) {
      const msg =
        uploadError.response?.data?.detail ||
        uploadError.response?.data?.message ||
        "Document upload failed.";
      setError(msg);
      toast.error(msg);
    } finally {
      setUploading(false);
    }
  };

  const handleDelete = async (documentId) => {
    if (!window.confirm("Delete this document from the knowledge base?")) return;

    setError("");
    try {
      await aiService.deleteDocument(Number(businessId), documentId);
      setDocuments((previous) => previous.filter((item) => item.id !== documentId));
      toast.success("Document deleted from knowledge base.");
    } catch (deleteError) {
      const msg =
        deleteError.response?.data?.detail ||
        deleteError.response?.data?.message ||
        "Unable to delete the document.";
      setError(msg);
      toast.error(msg);
    }
  };

  const submitQuestion = async (rawText) => {
    const text = rawText.trim();
    if (!text || !businessId || sending) return;

    setSending(true);
    setError("");
    setMessages((previous) => [...previous, { role: "user", content: text, sources: [] }]);
    setQuestion("");

    const history = [...messages, { role: "user", content: text, sources: [] }].slice(-12);

    try {
      const response = await aiService.chat({
        businessId: Number(businessId),
        question: text,
        conversationId,
        history,
      });
      setConversationId(response.conversationId);
      setMessages((previous) => [
        ...previous,
        {
          role: "assistant",
          content: response.answer,
          route: response.route || "RAG",
          sources: response.sources || [],
        },
      ]);
    } catch (chatError) {
      const msg =
        chatError.response?.data?.detail ||
        chatError.response?.data?.message ||
        "The AI service could not answer this question.";
      setError(msg);
      setMessages((previous) => [
        ...previous,
        {
          role: "assistant",
          content: "I could not process that question. Please check the service connection and try again.",
          sources: [],
        },
      ]);
    } finally {
      setSending(false);
    }
  };

  const handleSend = (event) => {
    event.preventDefault();
    submitQuestion(question);
  };

  const handleBusinessChange = (event) => {
    selectBusiness(event.target.value);
  };

  const formatDate = (value) => {
    if (!value) return "—";
    const date = new Date(value);
    return Number.isNaN(date.getTime())
      ? value
      : date.toLocaleDateString("en-IN", { day: "2-digit", month: "short", year: "numeric" });
  };

  return (
    <div className="ai-analyst-page">
      <PageHeader
        title="AI Analyst"
        description="Ask questions answered from live business analytics or uploaded documents."
      />

      {error && (
        <div className="ai-error-banner" role="alert">
          <AlertCircle size={16} />
          <span>{error}</span>
        </div>
      )}

      <div className="ai-business-bar">
        <label htmlFor="ai-business">Business scope</label>
        <div className="ai-business-select-wrap">
          <Building2 size={16} />
          <select id="ai-business" value={businessId || ""} onChange={handleBusinessChange}>
            {businesses.length === 0 && <option value="">No businesses found</option>}
            {businesses.map((business) => (
              <option key={business.id} value={business.id}>{business.name}</option>
            ))}
          </select>
        </div>
      </div>

      <div className="ai-analyst-grid">
        <aside className="ai-knowledge-panel">
          <div className="ai-panel-heading">
            <div>
              <h3>Knowledge Base</h3>
              <p>{documents.length} uploaded document{documents.length === 1 ? "" : "s"}</p>
            </div>
          </div>

          <label className="ai-upload-control">
            <input
              ref={fileInputRef}
              type="file"
              accept=".pdf,.docx,.txt"
              onChange={(event) => setSelectedFile(event.target.files[0] || null)}
            />
            <Upload size={18} />
            <span>{selectedFile ? selectedFile.name : "Choose PDF, DOCX or TXT"}</span>
          </label>

          <button
            type="button"
            className="ai-upload-button"
            onClick={handleUpload}
            disabled={uploading || !selectedFile}
          >
            {uploading ? "Processing document…" : "Upload to knowledge base"}
          </button>

          <div className="ai-document-list">
            {loadingDocuments ? (
              <div className="ai-empty-list">Loading documents…</div>
            ) : documents.length === 0 ? (
              <div className="ai-empty-list">
                <FileText size={21} />
                <span>No documents uploaded</span>
              </div>
            ) : (
              documents.map((document) => (
                <div className="ai-document-row" key={document.id}>
                  <div className="ai-document-icon"><FileText size={17} /></div>
                  <div className="ai-document-details">
                    <strong title={document.file_name || document.fileName}>{document.file_name || document.fileName}</strong>
                    <span>{formatDate(document.uploaded_at || document.uploadedAt)}</span>
                    <div className={`ai-document-status ai-status-${String(document.status).toLowerCase()}`}>
                      {document.status === "COMPLETED" ? <CheckCircle2 size={12} /> : <Clock3 size={12} />}
                      {document.status}
                    </div>
                  </div>
                  <button
                    type="button"
                    className="ai-document-delete"
                    onClick={() => handleDelete(document.id)}
                    title="Delete document"
                  >
                    <Trash2 size={15} />
                  </button>
                </div>
              ))
            )}
          </div>
        </aside>

        <section className="ai-chat-panel">
          <div className="ai-chat-heading">
            <div className="ai-chat-heading-icon"><Bot size={19} /></div>
            <div>
              <h3>RevenueLens Intelligence</h3>
              <p>Answers from live MySQL analytics and uploaded documents</p>
            </div>
          </div>

          <div className="ai-messages" aria-live="polite">
            {messages.map((message, index) => {
              const isAssistant = message.role === "assistant";
              const { body, extractedSources } = isAssistant
                ? extractTrailingSourcesSection(message.content)
                : { body: message.content, extractedSources: [] };
              const apiSources = Array.isArray(message.sources) ? message.sources : [];
              const displaySources =
                apiSources.length > 0 ? apiSources : extractedSources;
              const renderedContent = isAssistant ? body : message.content;

              return (
                <div
                  key={`${message.role}-${index}`}
                  className={`ai-message ai-message-${message.role}`}
                >
                  {isAssistant && (
                    <div className="ai-message-avatar">
                      <Bot size={15} />
                    </div>
                  )}
                  <div className="ai-message-content">
                    {isAssistant && message.route && (
                      <div
                        className={`ai-route-badge ${
                          message.route === "DATABASE"
                            ? "ai-route-database"
                            : "ai-route-rag"
                        }`}
                      >
                        {message.route === "DATABASE" ? (
                          <>
                            <Database size={10} /> Database Intelligence
                          </>
                        ) : (
                          <>
                            <FileText size={10} /> Document RAG
                          </>
                        )}
                      </div>
                    )}

                    {(renderedContent || !isAssistant) && (
                      <div
                        className={`ai-message-bubble ${
                          isAssistant
                            ? "ai-bubble-assistant"
                            : "ai-bubble-user"
                        }`}
                      >
                        {isAssistant ? (
                          <MarkdownMessage content={renderedContent} />
                        ) : (
                          <p className="ai-user-text">{message.content}</p>
                        )}
                      </div>
                    )}

                    {isAssistant && displaySources.length > 0 && (
                      <div className="ai-source-list" aria-label="Sources">
                        <span>Sources</span>
                        <div className="ai-source-chips">
                          {displaySources.map((source, sourceIndex) => (
                            <div
                              className="ai-source-chip"
                              key={`${source.documentName}-${source.pageNumber}-${sourceIndex}`}
                            >
                              <FileText size={12} />
                              <span>
                                {source.documentName}
                                {source.pageNumber
                                  ? ` · ${
                                      /^\d+$/.test(String(source.pageNumber))
                                        ? `Page ${source.pageNumber}`
                                        : source.pageNumber
                                    }`
                                  : ""}
                              </span>
                            </div>
                          ))}
                        </div>
                      </div>
                    )}
                  </div>
                </div>
              );
            })}

            {sending && (
              <div className="ai-message ai-message-assistant">
                <div className="ai-message-avatar"><Bot size={15} /></div>
                <div className="ai-loading-message"><span /><span /><span /></div>
              </div>
            )}
            <div ref={messagesEndRef} />
          </div>

          <div className="ai-example-prompts" aria-label="Example questions">
            {examplePrompts.map((prompt) => (
              <button
                key={prompt}
                type="button"
                className="ai-example-chip"
                disabled={!businessId || sending}
                onClick={() => submitQuestion(prompt)}
              >
                {prompt}
              </button>
            ))}
          </div>

          <form className="ai-chat-form" onSubmit={handleSend}>
            <textarea
              value={question}
              onChange={(event) => setQuestion(event.target.value)}
              onKeyDown={(event) => {
                if (event.key === "Enter" && !event.shiftKey) handleSend(event);
              }}
              placeholder="Ask about your sales metrics or uploaded documents…"
              rows={2}
              disabled={!businessId || sending}
            />
            <button type="submit" disabled={!question.trim() || !businessId || sending} title="Send question">
              <Send size={17} />
            </button>
          </form>
        </section>
      </div>
    </div>
  );
}

export default AIAnalyst;
