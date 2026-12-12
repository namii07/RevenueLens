import api from "./api";

const aiService = {
  listDocuments: (businessId) =>
    api.get("/api/ai/documents", { params: { businessId } }).then((response) => response.data),

  uploadDocument: (businessId, file) => {
    const formData = new FormData();
    formData.append("file", file);
    formData.append("businessId", String(businessId));

    return api
      .post("/api/ai/documents", formData, {
        params: { businessId },
        headers: { "Content-Type": "multipart/form-data" },
      })
      .then((response) => response.data);
  },

  deleteDocument: (businessId, documentId) =>
    api
      .delete(`/api/ai/documents/${documentId}`, { params: { businessId } })
      .then((response) => response.data),

  chat: (payload) =>
    api.post("/api/ai/chat", payload).then((response) => response.data),

  getHistory: (businessId, conversationId) =>
    api
      .get(`/api/ai/history/${conversationId}`, { params: { businessId } })
      .then((response) => response.data),

  getDocuments: (businessId) =>
    aiService.listDocuments(businessId).then((items) => ({ data: items || [] })),
  sendMessage: (payload) =>
    aiService.chat(payload).then((data) => ({ data })),
};

export default aiService;
