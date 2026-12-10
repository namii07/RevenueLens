import api from "./api";

const importService = {
  list: (businessId) =>
    api.get(`/api/imports/business/${businessId}`).then((r) => r.data),

  upload: (businessId, file, importType = "Sales") => {
    const formData = new FormData();
    formData.append("file", file);
    return api
      .post("/api/imports/upload", formData, {
        params: { businessId, importType },
        headers: { "Content-Type": "multipart/form-data" },
      })
      .then((r) => r.data);
  },

  remove: (id) => api.delete(`/api/imports/${id}`).then((r) => r.data),

  downloadTemplate: (type = "Sales") =>
    api
      .get("/api/imports/template", {
        params: { type },
        responseType: "blob",
      })
      .then((r) => r.data),
};

export default importService;
