import React from "react";
import { NavLink, useNavigate } from "react-router-dom";
import {
  LayoutDashboard,
  Building2,
  Package,
  Users,
  Receipt,
  Upload,
  ChartNoAxesCombined,
  FileBarChart,
  UserCircle,
  LogOut,
  TrendingUp,
  Bot,
  BookOpen,
} from "lucide-react";

import { useAuth } from "../../context/AuthContext";
import "./Sidebar.css";

const navigationItems = [
  { label: "Dashboard", path: "/dashboard", icon: LayoutDashboard },
  { label: "Businesses", path: "/businesses", icon: Building2 },
  { label: "Products", path: "/products", icon: Package },
  { label: "Customers", path: "/customers", icon: Users },
  { label: "Transactions", path: "/transactions", icon: Receipt },
  { label: "Data Imports", path: "/imports", icon: Upload },
  { label: "Analytics", path: "/analytics", icon: ChartNoAxesCombined },
  { label: "AI Analyst", path: "/ai-analyst", icon: Bot },
  { label: "Knowledge Base", path: "/knowledge-base", icon: BookOpen },
  { label: "Reports", path: "/reports", icon: FileBarChart },
];

function Sidebar({ isOpen, onClose }) {
  const { logout } = useAuth();
  const navigate = useNavigate();

  const handleLogout = () => {
    logout();
    navigate("/login");
  };

  return (
    <>
      {isOpen && (
        <div className="sidebar-overlay" onClick={onClose}></div>
      )}

      <aside className={`sidebar ${isOpen ? "sidebar-open" : ""}`}>
        <div className="sidebar-brand">
          <div className="brand-icon">
            <TrendingUp size={23} />
          </div>

          <div className="brand-details">
            <h2>RevenueLens</h2>
            <span>Business Intelligence</span>
          </div>
        </div>

        <div className="sidebar-section-label">
          WORKSPACE
        </div>

        <nav className="sidebar-navigation">
          {navigationItems.map((item) => {
            const Icon = item.icon;

            return (
              <NavLink
                key={item.path}
                to={item.path}
                onClick={onClose}
                className={({ isActive }) =>
                  `sidebar-link ${isActive ? "active" : ""}`
                }
              >
                <Icon size={19} strokeWidth={1.8} />
                <span>{item.label}</span>
              </NavLink>
            );
          })}
        </nav>

        <div className="sidebar-bottom">
          <NavLink
            to="/profile"
            onClick={onClose}
            className={({ isActive }) =>
              `sidebar-link ${isActive ? "active" : ""}`
            }
          >
            <UserCircle size={19} strokeWidth={1.8} />
            <span>My Profile</span>
          </NavLink>

          <button className="sidebar-logout" onClick={handleLogout}>
            <LogOut size={19} strokeWidth={1.8} />
            <span>Logout</span>
          </button>
        </div>
      </aside>
    </>
  );
}

export default Sidebar;
