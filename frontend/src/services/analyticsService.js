import api from "./api";

const analyticsService = {
  dashboard: (businessId) =>
    api.get(`/api/analytics/dashboard/${businessId}`).then((r) => r.data),

  dashboardFiltered: (businessId, startDate, endDate) =>
    api
      .get(`/api/analytics/dashboard/${businessId}/filter`, {
        params: { startDate, endDate },
      })
      .then((r) => r.data),

  revenueTrend: (businessId, startDate, endDate) =>
    api
      .get(`/api/analytics/revenue-trend/${businessId}`, {
        params: { startDate, endDate },
      })
      .then((r) => r.data),

  products: (businessId) =>
    api.get(`/api/analytics/products/${businessId}`).then((r) => r.data),

  productsFiltered: (businessId, startDate, endDate) =>
    api
      .get(`/api/analytics/products/${businessId}/filter`, {
        params: { startDate, endDate },
      })
      .then((r) => r.data),

  regions: (businessId) =>
    api.get(`/api/analytics/regions/${businessId}`).then((r) => r.data),

  regionsFiltered: (businessId, startDate, endDate) =>
    api
      .get(`/api/analytics/regions/${businessId}/filter`, {
        params: { startDate, endDate },
      })
      .then((r) => r.data),

  customers: (businessId) =>
    api.get(`/api/analytics/customers/${businessId}`).then((r) => r.data),

  customersFiltered: (businessId, startDate, endDate) =>
    api
      .get(`/api/analytics/customers/${businessId}/filter`, {
        params: { startDate, endDate },
      })
      .then((r) => r.data),

  categories: (businessId) =>
    api.get(`/api/analytics/categories/${businessId}`).then((r) => r.data),

  categoriesFiltered: (businessId, startDate, endDate) =>
    api
      .get(`/api/analytics/categories/${businessId}/filter`, {
        params: { startDate, endDate },
      })
      .then((r) => r.data),

  insights: (businessId) =>
    api.get(`/api/analytics/insights/${businessId}`).then((r) => r.data),

  insightsFiltered: (businessId, startDate, endDate) =>
    api
      .get(`/api/analytics/insights/${businessId}/filter`, {
        params: { startDate, endDate },
      })
      .then((r) => r.data),

  exportReport: (businessId, reportType, format, startDate, endDate, filters = {}) => {
    const params = { businessId, reportType, format };
    if (startDate && endDate) {
      params.startDate = startDate;
      params.endDate = endDate;
    }
    if (filters.category && filters.category !== "All") {
      params.category = filters.category;
    }
    if (filters.product && filters.product !== "All") {
      params.product = filters.product;
    }
    if (filters.region && filters.region !== "All") {
      params.region = filters.region;
    }
    return api.get("/api/reports/export", {
      params,
      responseType: "blob",
    });
  },
};

export default analyticsService;
