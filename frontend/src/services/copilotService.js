import api from "./api";

const copilotService = {
  listConversations: (search = "") => {
    const params = {};
    if (search && search.trim()) {
      params.search = search.trim();
    }
    return api
      .get("/api/copilot/conversations", { params })
      .then((response) => response.data);
  },

  createConversation: ({ title, businessId, currentPage } = {}) =>
    api
      .post("/api/copilot/conversations", {
        title: title || undefined,
        businessId: businessId != null && businessId !== "" ? Number(businessId) : null,
        currentPage: currentPage || undefined,
      })
      .then((response) => response.data),

  getConversation: (conversationId) =>
    api
      .get(`/api/copilot/conversations/${conversationId}`)
      .then((response) => response.data),

  renameConversation: (conversationId, title) =>
    api
      .patch(`/api/copilot/conversations/${conversationId}`, { title })
      .then((response) => response.data),

  deleteConversation: (conversationId) =>
    api
      .delete(`/api/copilot/conversations/${conversationId}`)
      .then((response) => response.data),

  chat: ({ conversationId, message, businessId, currentPage }) =>
    api
      .post("/api/copilot/chat", {
        conversationId: conversationId || null,
        message,
        businessId: businessId != null && businessId !== "" ? Number(businessId) : null,
        currentPage: currentPage || undefined,
      })
      .then((response) => response.data),

  regenerate: (conversationId, { businessId, currentPage } = {}) =>
    api
      .post(`/api/copilot/conversations/${conversationId}/regenerate`, {
        businessId: businessId != null && businessId !== "" ? Number(businessId) : null,
        currentPage: currentPage || undefined,
      })
      .then((response) => response.data),

  getPulse: ({ businessId, currentPage } = {}) => {
    const params = {};
    if (businessId != null && businessId !== "") {
      params.businessId = Number(businessId);
    }
    if (currentPage) {
      params.currentPage = currentPage;
    }
    return api
      .get("/api/copilot/pulse", { params })
      .then((response) => response.data);
  },

  downloadReport: async (report) => {
    if (!report) return;
    const endpoint = report.downloadEndpoint || "/api/reports/export";
    const response = await api.get(endpoint, {
      params: report.queryParams || {},
      responseType: "blob",
    });
    const blob = new Blob([response.data], {
      type: response.headers?.["content-type"] || "application/octet-stream",
    });
    const url = window.URL.createObjectURL(blob);
    const link = document.createElement("a");
    link.href = url;
    link.setAttribute("download", report.fileName || "revenuelens-report.pdf");
    document.body.appendChild(link);
    link.click();
    link.remove();
    setTimeout(() => window.URL.revokeObjectURL(url), 1000);
  },
};

export default copilotService;
