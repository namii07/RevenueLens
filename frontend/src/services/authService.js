
import api from "./api";

const authService = {
  // Register a new user
  register: async (userData) => {
    const response = await api.post("/api/users", userData);
    return response.data;
  },

  // Login an existing user
  login: async (credentials) => {
    const response = await api.post("/api/auth/login", credentials);
    return response.data;
  },

  // Get logged-in user's profile
  getProfile: async () => {
    const response = await api.get("/api/users/me");
    return response.data;
  },

  // Logout
  logout: () => {
    localStorage.removeItem("revenuelens_token");
    localStorage.removeItem("revenuelens_user");
  },
};

export default authService;
