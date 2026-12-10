import api from "./api";

const businessService = {
  list: () => api.get("/api/businesses/my-businesses").then((response) => response.data),
  get: (id) => api.get(`/api/businesses/${id}`).then((response) => response.data),
  create: (business) => api.post("/api/businesses", business).then((response) => response.data),
  update: (id, business) => api.put(`/api/businesses/${id}`, business).then((response) => response.data),
  delete: (id) => api.delete(`/api/businesses/${id}`).then((response) => response.data),
};

export default businessService;
