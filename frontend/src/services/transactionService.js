import api from "./api";

const transactionService = {
  list: (businessId) =>
    api.get(`/api/transactions/business/${businessId}`).then((r) => r.data),
  create: (businessId, transaction) =>
    api
      .post("/api/transactions", transaction, { params: { businessId } })
      .then((r) => r.data),
  update: (id, transaction) =>
    api.put(`/api/transactions/${id}`, transaction).then((r) => r.data),
  delete: (id) =>
    api.delete(`/api/transactions/${id}`).then((r) => r.data),
};

export default transactionService;
