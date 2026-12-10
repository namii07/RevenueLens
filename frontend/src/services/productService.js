import api from "./api";

const productService = {
  list: (businessId) =>
    api.get(`/api/products/business/${businessId}`).then((r) => r.data),
  create: (businessId, product) =>
    api
      .post("/api/products", product, { params: { businessId } })
      .then((r) => r.data),
  update: (id, product) =>
    api.put(`/api/products/${id}`, product).then((r) => r.data),
  delete: (id) => api.delete(`/api/products/${id}`).then((r) => r.data),
};

export default productService;
