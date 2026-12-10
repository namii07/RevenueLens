import React from "react";
import { Menu, Building2, ChevronRight } from "lucide-react";
import { useLocation, useNavigate } from "react-router-dom";
import { useAuth } from "../../context/AuthContext";
import { useBusiness } from "../../context/BusinessContext";

import "./Navbar.css";

const pageTitles = {
  "/dashboard": "Dashboard",
  "/businesses": "Businesses",
  "/products": "Products",
  "/customers": "Customers",
  "/transactions": "Transactions",
  "/imports": "Data Imports",
  "/analytics": "Analytics",
  "/ai-analyst": "AI Analyst",
  "/reports": "Reports",
  "/profile": "My Profile",
};

function Navbar({ onMenuClick }) {
  const location = useLocation();
  const navigate = useNavigate();
  const { user } = useAuth();
  const { businesses, activeBusinessId, selectBusiness } = useBusiness();

  const pageTitle = pageTitles[location.pathname] || "RevenueLens";

  const displayName =
    user?.name || user?.fullName || user?.email || "User";

  const initial = displayName.charAt(0).toUpperCase();

  return (
    <header className="navbar">
      <div className="navbar-left">
        <button
          type="button"
          className="navbar-menu-button"
          onClick={onMenuClick}
          aria-label="Open navigation"
        >
          <Menu size={22} />
        </button>

        <h1 className="navbar-page-title">{pageTitle}</h1>
      </div>

      <div className="navbar-right">
        <div className="navbar-workspace-select" title="Active business workspace">
          <Building2 size={15} />
          <select
            aria-label="Active business workspace"
            value={activeBusinessId || ""}
            onChange={(event) => selectBusiness(event.target.value)}
            disabled={businesses.length === 0}
          >
            {businesses.length === 0 ? (
              <option value="">No businesses</option>
            ) : (
              businesses.map((business) => (
                <option key={business.id} value={business.id}>
                  {business.name}
                </option>
              ))
            )}
          </select>
        </div>

        <button
          type="button"
          className="navbar-user"
          onClick={() => navigate("/profile")}
          aria-label="Open profile settings"
        >
          <div className="navbar-avatar">{initial}</div>

          <div className="navbar-user-details">
            <span className="navbar-user-name">{displayName}</span>
            <span className="navbar-user-role">Profile</span>
          </div>

          <ChevronRight size={15} className="navbar-chevron" />
        </button>
      </div>
    </header>
  );
}

export default Navbar;
