import React, {
  createContext,
  useContext,
  useState,
} from "react";

import authService from "../services/authService";

const AuthContext = createContext(null);

export const AuthProvider = ({ children }) => {
  const [token, setToken] = useState(
    localStorage.getItem("revenuelens_token")
  );

  const [user, setUser] = useState(() => {
    const savedUser = localStorage.getItem("revenuelens_user");

    try {
      return savedUser ? JSON.parse(savedUser) : null;
    } catch {
      return null;
    }
  });

  const [loading, setLoading] = useState(false);

  // Login
  const login = async (credentials) => {
    setLoading(true);

    try {
      const data = await authService.login(credentials);

      const jwtToken =
        data.token || data.accessToken || data.jwt;

      if (!jwtToken) {
        throw new Error("Authentication token was not returned by the server.");
      }

      let userData = data.user || null;
      if (!userData) {
        userData = await authService.getProfile();
      }

      localStorage.setItem("revenuelens_token", jwtToken);
      localStorage.setItem(
        "revenuelens_user",
        JSON.stringify(userData)
      );

      setToken(jwtToken);
      setUser(userData);

      return data;
    } finally {
      setLoading(false);
    }
  };

  // Update profile and sync session
  const updateProfile = async (payload) => {
    const data = await authService.updateProfile(payload);
    if (data.token) {
      localStorage.setItem("revenuelens_token", data.token);
      setToken(data.token);
    }
    if (data.user) {
      localStorage.setItem("revenuelens_user", JSON.stringify(data.user));
      setUser(data.user);
    }
    return data;
  };

  // Registration
  const register = async (userData) => {
    setLoading(true);

    try {
      return await authService.register(userData);
    } finally {
      setLoading(false);
    }
  };

  // Logout
  const logout = () => {
    authService.logout();
    setToken(null);
    setUser(null);
  };

  const isAuthenticated = Boolean(token);

  return (
    <AuthContext.Provider
      value={{
        user,
        token,
        loading,
        isAuthenticated,
        login,
        register,
        updateProfile,
        logout,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
};

// Custom authentication hook
export const useAuth = () => {
  const context = useContext(AuthContext);

  if (!context) {
    throw new Error(
      "useAuth must be used inside AuthProvider"
    );
  }

  return context;
};

export default AuthContext;
