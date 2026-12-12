import React, {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useRef,
  useState,
} from "react";
import { useLocation } from "react-router-dom";
import copilotService from "../services/copilotService";
import { useAuth } from "./AuthContext";
import { useBusiness } from "./BusinessContext";
import { extractCopilotErrorMessage } from "../utils/codeHighlightUtils";

const CopilotContext = createContext(null);

const WIDTH_STORAGE_KEY = "revenuelens_copilot_width";
export const COPILOT_MIN_WIDTH = 340;
export const COPILOT_MAX_WIDTH = 680;
export const COPILOT_DEFAULT_WIDTH = 440;

export function clampPanelWidth(width) {
  const num = Number(width);
  if (!Number.isFinite(num)) return COPILOT_DEFAULT_WIDTH;
  return Math.max(COPILOT_MIN_WIDTH, Math.min(COPILOT_MAX_WIDTH, Math.round(num)));
}

function getConvStorageKey(userId) {
  return userId ? `revenuelens_copilot_conv_${userId}` : null;
}

function getDismissedPulseKey(userId, bizId) {
  return userId && bizId ? `revenuelens_pulse_dismissed_${userId}_${bizId}` : null;
}

export function CopilotProvider({ children }) {
  const { isAuthenticated, user } = useAuth();
  const { activeBusinessId, activeBusiness, businesses } = useBusiness();
  const location = useLocation();

  const [mode, setMode] = useState("closed");
  const [panelWidth, setPanelWidthState] = useState(() =>
    clampPanelWidth(localStorage.getItem(WIDTH_STORAGE_KEY))
  );

  const [conversations, setConversations] = useState([]);
  const [searchQuery, setSearchQuery] = useState("");
  const [activeConversationId, setActiveConversationId] = useState(null);
  const [messages, setMessages] = useState([]);
  const [draft, setDraft] = useState("");

  const [pulse, setPulse] = useState(null);
  const [pulseLoading, setPulseLoading] = useState(false);
  const [dismissedInsightIds, setDismissedInsightIds] = useState([]);

  const [loadingConversations, setLoadingConversations] = useState(false);
  const [loadingMessages, setLoadingMessages] = useState(false);
  const [sending, setSending] = useState(false);
  const [regenerating, setRegenerating] = useState(false);
  const [error, setError] = useState("");
  const [lastFailedPrompt, setLastFailedPrompt] = useState(null);

  const userId = user?.id ?? null;
  const userIdRef = useRef(userId);
  userIdRef.current = userId;
  const prevBusinessIdRef = useRef(activeBusinessId);

  const setPanelWidth = useCallback((width) => {
    const clamped = clampPanelWidth(width);
    setPanelWidthState(clamped);
    localStorage.setItem(WIDTH_STORAGE_KEY, String(clamped));
  }, []);

  const persistActiveConv = useCallback((convId, uid) => {
    const key = getConvStorageKey(uid);
    if (!key) return;
    if (convId) localStorage.setItem(key, String(convId));
    else localStorage.removeItem(key);
  }, []);

  const loadConversations = useCallback(
    async (search = "") => {
      if (!isAuthenticated) return [];
      setLoadingConversations(true);
      try {
        const items = await copilotService.listConversations(search);
        const list = Array.isArray(items) ? items : [];
        setConversations(list);
        return list;
      } catch (err) {
        setError(extractCopilotErrorMessage(err));
        return [];
      } finally {
        setLoadingConversations(false);
      }
    },
    [isAuthenticated]
  );

  const refreshPulse = useCallback(async () => {
    if (!isAuthenticated || !activeBusinessId) {
      setPulse(null);
      return null;
    }
    setPulseLoading(true);
    try {
      const data = await copilotService.getPulse({
        businessId: activeBusinessId,
        currentPage: location.pathname,
      });
      setPulse(data);
      return data;
    } catch {
      return null;
    } finally {
      setPulseLoading(false);
    }
  }, [isAuthenticated, activeBusinessId, location.pathname]);

  const selectConversation = useCallback(
    async (conversationId) => {
      if (!conversationId) {
        setActiveConversationId(null);
        setMessages([]);
        persistActiveConv(null, userIdRef.current);
        return;
      }
      setActiveConversationId(conversationId);
      persistActiveConv(conversationId, userIdRef.current);
      setLoadingMessages(true);
      setError("");
      try {
        const detail = await copilotService.getConversation(conversationId);
        setMessages(Array.isArray(detail?.messages) ? detail.messages : []);
      } catch (err) {
        const status = err.response?.status;
        if (status === 404 || status === 403) {
          setActiveConversationId(null);
          setMessages([]);
          persistActiveConv(null, userIdRef.current);
        } else {
          setError(extractCopilotErrorMessage(err));
        }
      } finally {
        setLoadingMessages(false);
      }
    },
    [persistActiveConv]
  );

  // User login/logout reset
  useEffect(() => {
    if (!isAuthenticated || !userId) {
      setMode("closed");
      setConversations([]);
      setActiveConversationId(null);
      setMessages([]);
      setDraft("");
      setSearchQuery("");
      setPulse(null);
      setError("");
      setLastFailedPrompt(null);
      return;
    }

    let cancelled = false;
    (async () => {
      const list = await loadConversations("");
      if (cancelled) return;
      const savedId = localStorage.getItem(getConvStorageKey(userId));
      const matched = list.find((c) => String(c.id) === String(savedId));
      if (matched) {
        const belongsToOtherBiz =
          matched.activeBusinessId != null &&
          activeBusinessId != null &&
          String(matched.activeBusinessId) !== String(activeBusinessId);
        if (!belongsToOtherBiz) {
          await selectConversation(matched.id);
        } else {
          setActiveConversationId(null);
          setMessages([]);
          persistActiveConv(null, userId);
        }
      } else {
        setActiveConversationId(null);
        setMessages([]);
        persistActiveConv(null, userId);
      }
    })();

    return () => {
      cancelled = true;
    };
  }, [isAuthenticated, userId, activeBusinessId, loadConversations, selectConversation, persistActiveConv]);

  // Enforce context isolation when user switches active business: do not silently carry old business chat forward
  useEffect(() => {
    const prevBiz = prevBusinessIdRef.current;
    prevBusinessIdRef.current = activeBusinessId;
    if (prevBiz && activeBusinessId && String(prevBiz) !== String(activeBusinessId)) {
      const currentConv = conversations.find((c) => String(c.id) === String(activeConversationId));
      if (
        currentConv &&
        currentConv.activeBusinessId != null &&
        String(currentConv.activeBusinessId) !== String(activeBusinessId)
      ) {
        setActiveConversationId(null);
        setMessages([]);
        setError("");
        persistActiveConv(null, userIdRef.current);
      }
    }
  }, [activeBusinessId, conversations, activeConversationId, persistActiveConv]);

  // Sync dismissed Business Pulse insights per user+business for the session
  useEffect(() => {
    const key = getDismissedPulseKey(userId, activeBusinessId);
    if (!key) {
      setDismissedInsightIds([]);
      return;
    }
    try {
      const raw = sessionStorage.getItem(key);
      setDismissedInsightIds(raw ? JSON.parse(raw) : []);
    } catch {
      setDismissedInsightIds([]);
    }
  }, [userId, activeBusinessId]);

  // Load Business Pulse automatically when Copilot opens or page/business changes while open
  useEffect(() => {
    if (isAuthenticated && mode !== "closed" && activeBusinessId) {
      refreshPulse();
    }
  }, [isAuthenticated, mode, activeBusinessId, location.pathname, refreshPulse]);

  // Debounced server-side conversation search
  useEffect(() => {
    if (!isAuthenticated || !userId) return;
    const handle = setTimeout(() => {
      loadConversations(searchQuery);
    }, 220);
    return () => clearTimeout(handle);
  }, [searchQuery, isAuthenticated, userId, loadConversations]);

  const dismissPulseInsight = useCallback(
    (insightId) => {
      if (!insightId) return;
      setDismissedInsightIds((prev) => {
        const next = prev.includes(insightId) ? prev : [...prev, insightId];
        const key = getDismissedPulseKey(userIdRef.current, activeBusinessId);
        if (key) {
          sessionStorage.setItem(key, JSON.stringify(next));
        }
        return next;
      });
    },
    [activeBusinessId]
  );

  const visiblePulseInsights = useMemo(() => {
    const list = pulse?.insights || [];
    return list.filter((item) => !dismissedInsightIds.includes(item.id));
  }, [pulse, dismissedInsightIds]);

  const openPanel = useCallback(() => setMode("panel"), []);
  const openExpanded = useCallback(() => setMode("expanded"), []);
  const closeCopilot = useCallback(() => setMode("closed"), []);
  const toggleExpanded = useCallback(() => {
    setMode((prev) => (prev === "expanded" ? "panel" : "expanded"));
  }, []);

  const startNewChat = useCallback(() => {
    setActiveConversationId(null);
    setMessages([]);
    setError("");
    setLastFailedPrompt(null);
    persistActiveConv(null, userIdRef.current);
  }, [persistActiveConv]);

  const renameConversation = useCallback(async (conversationId, newTitle) => {
    const trimmed = String(newTitle || "").trim();
    if (!trimmed) return;
    setError("");
    try {
      const updated = await copilotService.renameConversation(conversationId, trimmed);
      setConversations((prev) =>
        prev.map((c) => (String(c.id) === String(conversationId) ? updated : c))
      );
    } catch (err) {
      setError(extractCopilotErrorMessage(err));
      throw err;
    }
  }, []);

  const deleteConversation = useCallback(
    async (conversationId) => {
      setError("");
      try {
        await copilotService.deleteConversation(conversationId);
        setConversations((prev) => prev.filter((c) => String(c.id) !== String(conversationId)));
        if (String(activeConversationId) === String(conversationId)) {
          setActiveConversationId(null);
          setMessages([]);
          persistActiveConv(null, userIdRef.current);
        }
      } catch (err) {
        setError(extractCopilotErrorMessage(err));
        throw err;
      }
    },
    [activeConversationId, persistActiveConv]
  );

  const activeConversation = useMemo(
    () => conversations.find((c) => String(c.id) === String(activeConversationId)) || null,
    [conversations, activeConversationId]
  );

  const conversationBusinessMismatch = Boolean(
    activeConversation?.activeBusinessId != null &&
      activeBusinessId != null &&
      String(activeConversation.activeBusinessId) !== String(activeBusinessId)
  );

  const sendMessage = useCallback(
    async (explicitText) => {
      const text = String(explicitText !== undefined ? explicitText : draft).trim();
      if (!text || sending || regenerating) return false;

      // Prevent querying a mismatched conversation after selecting a business-A thread in expanded history
      const targetConversationId = conversationBusinessMismatch ? null : activeConversationId;
      if (conversationBusinessMismatch) {
        setActiveConversationId(null);
        setMessages([]);
        persistActiveConv(null, userIdRef.current);
      }

      const usingDraft = explicitText === undefined;
      const tempUserId = `temp-user-${Date.now()}`;
      const optimisticUserMsg = {
        id: tempUserId,
        role: "user",
        content: text,
        route: "GENERAL_CHAT",
        pageContext: location.pathname,
        createdAt: new Date().toISOString(),
        optimistic: true,
      };

      setError("");
      setLastFailedPrompt(null);
      if (usingDraft) setDraft("");
      setMessages((prev) => (conversationBusinessMismatch ? [optimisticUserMsg] : [...prev, optimisticUserMsg]));
      setSending(true);

      try {
        const res = await copilotService.chat({
          conversationId: targetConversationId,
          message: text,
          businessId: activeBusinessId,
          currentPage: location.pathname,
        });

        setActiveConversationId(res.conversationId);
        persistActiveConv(res.conversationId, userIdRef.current);

        setMessages((prev) => {
          const withoutOptimistic = prev.filter((m) => m.id !== tempUserId);
          return [...withoutOptimistic, res.userMessage, res.assistantMessage].filter(Boolean);
        });

        loadConversations(searchQuery);
        return true;
      } catch (err) {
        setMessages((prev) => prev.filter((m) => m.id !== tempUserId));
        if (usingDraft) setDraft(text);
        setLastFailedPrompt(text);
        setError(extractCopilotErrorMessage(err));
        return false;
      } finally {
        setSending(false);
      }
    },
    [
      draft,
      sending,
      regenerating,
      activeConversationId,
      conversationBusinessMismatch,
      activeBusinessId,
      location.pathname,
      searchQuery,
      loadConversations,
      persistActiveConv,
    ]
  );

  const regenerateLast = useCallback(async () => {
    if (!activeConversationId || sending || regenerating || conversationBusinessMismatch) return;
    setError("");
    setRegenerating(true);
    try {
      const res = await copilotService.regenerate(activeConversationId, {
        businessId: activeBusinessId,
        currentPage: location.pathname,
      });
      const detail = await copilotService.getConversation(res.conversationId);
      setMessages(Array.isArray(detail?.messages) ? detail.messages : []);
      loadConversations(searchQuery);
    } catch (err) {
      setError(extractCopilotErrorMessage(err));
    } finally {
      setRegenerating(false);
    }
  }, [
    activeConversationId,
    conversationBusinessMismatch,
    sending,
    regenerating,
    activeBusinessId,
    location.pathname,
    searchQuery,
    loadConversations,
  ]);

  const retryLastFailed = useCallback(() => {
    if (lastFailedPrompt) {
      sendMessage(lastFailedPrompt);
    }
  }, [lastFailedPrompt, sendMessage]);

  const conversationBusinessName = useMemo(() => {
    if (activeConversation?.activeBusinessId == null) return null;
    const found = (businesses || []).find(
      (b) => String(b.id) === String(activeConversation.activeBusinessId)
    );
    return found?.name || `Business #${activeConversation.activeBusinessId}`;
  }, [activeConversation, businesses]);

  const value = {
    mode,
    panelWidth,
    conversations,
    activeConversation,
    activeConversationId,
    conversationBusinessMismatch,
    conversationBusinessName,
    messages,
    draft,
    searchQuery,
    pulse,
    visiblePulseInsights,
    pulseLoading,
    loadingConversations,
    loadingMessages,
    sending,
    regenerating,
    error,
    lastFailedPrompt,
    activeBusiness,
    currentPage: location.pathname,
    openPanel,
    openExpanded,
    closeCopilot,
    toggleExpanded,
    setPanelWidth,
    startNewChat,
    selectConversation,
    renameConversation,
    deleteConversation,
    sendMessage,
    regenerateLast,
    retryLastFailed,
    setDraft,
    setSearchQuery,
    refreshPulse,
    dismissPulseInsight,
    clearError: () => setError(""),
  };

  return <CopilotContext.Provider value={value}>{children}</CopilotContext.Provider>;
}

export function useCopilot() {
  const ctx = useContext(CopilotContext);
  if (!ctx) throw new Error("useCopilot must be used inside CopilotProvider");
  return ctx;
}

export default CopilotContext;
