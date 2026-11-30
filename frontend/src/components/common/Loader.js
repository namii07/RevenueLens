
import React from "react";
import "./Loader.css";

function Loader({ message = "Loading...", fullPage = false }) {
  return (
    <div className={`loader-container ${fullPage ? "loader-full-page" : ""}`}>
      <div className="loader-spinner"></div>
      <p>{message}</p>
    </div>
  );
}

export default Loader;
