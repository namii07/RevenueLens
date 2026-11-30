
import React, { useState } from "react";
import { Outlet } from "react-router-dom";

import Sidebar from "./Sidebar";
import Navbar from "./Navbar";

import "./MainLayout.css";

function MainLayout() {
  const [sidebarOpen, setSidebarOpen] = useState(false);

  const closeSidebar = () => {
    setSidebarOpen(false);
  };

  return (
    <div className="main-layout">
      <Sidebar
        isOpen={sidebarOpen}
        onClose={closeSidebar}
      />

      <div className="main-layout-content">
        <Navbar
          onMenuClick={() => setSidebarOpen(true)}
        />

        <main className="main-page-content">
          <Outlet />
        </main>
      </div>
    </div>
  );
}

export default MainLayout;
