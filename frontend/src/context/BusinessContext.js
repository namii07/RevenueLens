import React, { createContext, useContext, useEffect, useState, useCallback } from "react";
import businessService from "../services/businessService";
import { useAuth } from "./AuthContext";

const BusinessContext = createContext(null);

export function BusinessProvider({ children }) {
  const { isAuthenticated } = useAuth();
  const [businesses, setBusinesses] = useState([]);
  const [activeBusinessId, setActiveBusinessId] = useState(() =>
    localStorage.getItem("revenuelens_active_business")
  );
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");

  const refreshBusinesses = useCallback(async () => {
    if (!isAuthenticated) {
      setBusinesses([]);
      setActiveBusinessId(null);
      return [];
    }

    setLoading(true);
    setError("");
    try {
      const items = await businessService.list();
      const accessibleBusinesses = Array.isArray(items) ? items : [];
      setBusinesses(accessibleBusinesses);

      const persistedId = localStorage.getItem("revenuelens_active_business");
      const persistedExists = accessibleBusinesses.some(
        (business) => String(business.id) === String(persistedId)
      );

      if (accessibleBusinesses.length === 0) {
        setActiveBusinessId(null);
        localStorage.removeItem("revenuelens_active_business");
      } else if (!persistedExists) {
        const firstId = String(accessibleBusinesses[0].id);
        setActiveBusinessId(firstId);
        localStorage.setItem("revenuelens_active_business", firstId);
      }

      return accessibleBusinesses;
    } catch (loadError) {
      setError(loadError.response?.data?.message || "Unable to load businesses.");
      return [];
    } finally {
      setLoading(false);
    }
  }, [isAuthenticated]);

  const selectBusiness = (businessId) => {
    const id = businessId == null ? null : String(businessId);
    setActiveBusinessId(id);
    if (id) localStorage.setItem("revenuelens_active_business", id);
    else localStorage.removeItem("revenuelens_active_business");
  };

  useEffect(() => {
    refreshBusinesses();
  }, [isAuthenticated, refreshBusinesses]);

  return (
    <BusinessContext.Provider
      value={{
        businesses,
        activeBusinessId,
        activeBusiness: businesses.find((business) => String(business.id) === String(activeBusinessId)) || null,
        loading,
        error,
        refreshBusinesses,
        selectBusiness,
      }}
    >
      {children}
    </BusinessContext.Provider>
  );
}

export function useBusiness() {
  const context = useContext(BusinessContext);
  if (!context) throw new Error("useBusiness must be used inside BusinessProvider");
  return context;
}

export default BusinessContext;
