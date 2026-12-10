import api from "./api";

const customerService = {
  list: (businessId) =>
    api.get(`/api/customers/business/${businessId}`).then((r) => r.data),
  create: (businessId, customer) =>
    api
      .post("/api/customers", customer, { params: { businessId } })
      .then((r) => r.data),
  update: (id, customer) =>
    api.put(`/api/customers/${id}`, customer).then((r) => r.data),
  transactions: (id) =>
    api.get(`/api/customers/${id}/transactions`).then((r) => r.data),
  delete: (id) => api.delete(`/api/customers/${id}`).then((r) => r.data),
};

export default customerService;
