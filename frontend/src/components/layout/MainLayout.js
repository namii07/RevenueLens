
import React, { useState } from "react";
import { Outlet } from "react-router-dom";

import Sidebar from "./Sidebar";
import Navbar from "./Navbar";
import { CopilotProvider } from "../../context/CopilotContext";
import CopilotLauncher from "../copilot/CopilotLauncher";
import CopilotDrawer from "../copilot/CopilotDrawer";

import "./MainLayout.css";

function MainLayout() {
  const [sidebarOpen, setSidebarOpen] = useState(false);

  const closeSidebar = () => {
    setSidebarOpen(false);
  };

  return (
    <CopilotProvider>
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

        <CopilotLauncher />
        <CopilotDrawer />
      </div>
    </CopilotProvider>
  );
}

export default MainLayout;
