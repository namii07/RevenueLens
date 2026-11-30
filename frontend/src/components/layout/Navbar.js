
import React from "react";
import { Menu, Bell, ChevronDown } from "lucide-react";
import { useLocation } from "react-router-dom";
import { useAuth } from "../../context/AuthContext";

import "./Navbar.css";

const pageTitles = {
  "/dashboard": "Dashboard",
  "/businesses": "Businesses",
  "/products": "Products",
  "/customers": "Customers",
  "/transactions": "Transactions",
  "/imports": "Data Imports",
  "/analytics": "Analytics",
  "/reports": "Reports",
  "/profile": "My Profile",
};

function Navbar({ onMenuClick }) {
  const location = useLocation();
  const { user } = useAuth();

  const pageTitle = pageTitles[location.pathname] || "RevenueLens";

  const displayName =
    user?.name || user?.fullName || user?.email || "User";

  const initial = displayName.charAt(0).toUpperCase();

  return (
    <header className="navbar">
      <div className="navbar-left">
        <button
          className="navbar-menu-button"
          onClick={onMenuClick}
          aria-label="Open navigation"
        >
          <Menu size={22} />
        </button>

        <h1 className="navbar-page-title">{pageTitle}</h1>
      </div>

      <div className="navbar-right">
        <button
          className="navbar-icon-button"
          aria-label="Notifications"
        >
          <Bell size={19} />
        </button>

        <div className="navbar-user">
          <div className="navbar-avatar">{initial}</div>

          <div className="navbar-user-details">
            <span className="navbar-user-name">{displayName}</span>
            <span className="navbar-user-role">Account</span>
          </div>

          <ChevronDown size={16} className="navbar-chevron" />
        </div>
      </div>
    </header>
  );
}

export default Navbar;
