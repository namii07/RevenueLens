import React, { useRef, useState } from "react";
import {
  Upload,
  FileSpreadsheet,
  FileText,
  CheckCircle2,
  Clock,
  AlertCircle,
  Trash2,
} from "lucide-react";

import PageHeader from "../components/layout/PageHeader";
import Button from "../components/common/Button";
import "./Imports.css";

const initialHistory = [
  {
    id: 1,
    fileName: "november_sales.csv",
    type: "Sales",
    date: "28 Nov 2026",
    records: 450,
    successful: 445,
    failed: 5,
    status: "Completed",
  },
  {
    id: 2,
    fileName: "product_catalog.xlsx",
    type: "Products",
    date: "26 Nov 2026",
    records: 120,
    successful: 120,
    failed: 0,
    status: "Completed",
  },
  {
    id: 3,
    fileName: "customer_data.csv",
    type: "Customers",
    date: "24 Nov 2026",
    records: 300,
    successful: 0,
    failed: 0,
    status: "Processing",
  },
];

function Imports() {
  const fileInputRef = useRef(null);

  const [selectedFile, setSelectedFile] = useState(null);
  const [importType, setImportType] = useState("Sales");
  const [history, setHistory] = useState(initialHistory);
  const [isDragging, setIsDragging] = useState(false);

  const handleFile = (file) => {
    if (!file) return;

    const validExtensions = [".csv", ".xls", ".xlsx"];
    const fileName = file.name.toLowerCase();

    const isValid = validExtensions.some((extension) =>
      fileName.endsWith(extension)
    );

    if (!isValid) {
      alert("Please select a CSV, XLS or XLSX file.");
      return;
    }

    setSelectedFile(file);
  };

  const handleFileChange = (event) => {
    handleFile(event.target.files[0]);
  };

  const handleDrop = (event) => {
    event.preventDefault();
    setIsDragging(false);
    handleFile(event.dataTransfer.files[0]);
  };

  const handleImport = () => {
    if (!selectedFile) {
      alert("Please select a file first.");
      return;
    }

    const newEntry = {
      id: Date.now(),
      fileName: selectedFile.name,
      type: importType,
      date: new Date().toLocaleDateString("en-IN"),
      records: 0,
      successful: 0,
      failed: 0,
      status: "Processing",
    };

    setHistory((previous) => [newEntry, ...previous]);
    setSelectedFile(null);

    if (fileInputRef.current) {
      fileInputRef.current.value = "";
    }

    alert(
      "Import added to the local preview. Backend integration is required to process the file."
    );
  };

  const handleDelete = (id) => {
    if (!window.confirm("Remove this import record?")) return;

    setHistory((previous) =>
      previous.filter((entry) => entry.id !== id)
    );
  };

  const completedCount = history.filter(
    (entry) => entry.status === "Completed"
  ).length;

  const failedCount = history.filter(
    (entry) => entry.status === "Failed"
  ).length;

  const totalRecords = history.reduce(
    (total, entry) => total + entry.records,
    0
  );

  const getStatusIcon = (status) => {
    if (status === "Completed") {
      return <CheckCircle2 size={15} />;
    }

    if (status === "Processing") {
      return <Clock size={15} />;
    }

    return <AlertCircle size={15} />;
  };

  return (
    <div className="imports-page">
      <PageHeader
        title="Data Imports"
        description="Upload sales, products and customer data using CSV or Excel files."
      />

      <div className="imports-summary">
        <div className="import-summary-card">
          <span>Total Records</span>
          <h3>{totalRecords.toLocaleString("en-IN")}</h3>
        </div>

        <div className="import-summary-card">
          <span>Completed Imports</span>
          <h3>{completedCount}</h3>
        </div>

        <div className="import-summary-card">
          <span>Failed Imports</span>
          <h3>{failedCount}</h3>
        </div>
      </div>

      <div className="import-upload-section">
        <div className="import-section-heading">
          <h3>Upload Data</h3>
          <p>Import your business data into RevenueLens.</p>
        </div>

        <div className="import-type-field">
          <label className="form-label">Select import type</label>

          <select
            className="form-select"
            value={importType}
            onChange={(event) => setImportType(event.target.value)}
          >
            <option value="Sales">Sales Transactions</option>
            <option value="Products">Products</option>
            <option value="Customers">Customers</option>
          </select>
        </div>

        <div
          className={`import-dropzone ${isDragging ? "dragging" : ""}`}
          onDragOver={(event) => {
            event.preventDefault();
            setIsDragging(true);
          }}
          onDragLeave={() => setIsDragging(false)}
          onDrop={handleDrop}
        >
          <div className="import-upload-icon">
            <Upload size={25} />
          </div>

          <h3>Drag and drop your file here</h3>
          <p>or select a file from your computer</p>

          <button
            type="button"
            className="import-browse-button"
            onClick={() => fileInputRef.current?.click()}
          >
            Browse Files
          </button>

          <input
            ref={fileInputRef}
            type="file"
            accept=".csv,.xls,.xlsx"
            hidden
            onChange={handleFileChange}
          />

          <span className="import-file-hint">
            Supported formats: CSV, XLS, XLSX
          </span>
        </div>

        {selectedFile && (
          <div className="selected-import-file">
            <div className="selected-file-info">
              <FileSpreadsheet size={22} />

              <div>
                <strong>{selectedFile.name}</strong>
                <span>
                  {(selectedFile.size / 1024).toFixed(1)} KB
                </span>
              </div>
            </div>

            <button
              type="button"
              onClick={() => setSelectedFile(null)}
              aria-label="Remove selected file"
            >
              <Trash2 size={17} />
            </button>
          </div>
        )}

        <div className="import-upload-actions">
          <Button
            onClick={handleImport}
            disabled={!selectedFile}
          >
            <Upload size={16} />
            Start Import
          </Button>
        </div>
      </div>

      <div className="import-history-section">
        <div className="import-section-heading">
          <h3>Import History</h3>
          <p>Review your previous data import activities.</p>
        </div>

        <div className="import-history-table-container">
          <table className="import-history-table">
            <thead>
              <tr>
                <th>File Name</th>
                <th>Import Type</th>
                <th>Import Date</th>
                <th>Total Rows</th>
                <th>Successful</th>
                <th>Failed</th>
                <th>Status</th>
                <th>Action</th>
              </tr>
            </thead>

            <tbody>
              {history.map((entry) => (
                <tr key={entry.id}>
                  <td>
                    <div className="import-file-name">
                      {entry.fileName.toLowerCase().endsWith(".csv") ? (
                        <FileText size={17} />
                      ) : (
                        <FileSpreadsheet size={17} />
                      )}
                      <strong>{entry.fileName}</strong>
                    </div>
                  </td>

                  <td>{entry.type}</td>
                  <td>{entry.date}</td>
                  <td>{entry.records}</td>
                  <td className="import-success-count">
                    {entry.successful}
                  </td>
                  <td className="import-failed-count">
                    {entry.failed}
                  </td>

                  <td>
                    <span
                      className={`import-status ${entry.status.toLowerCase()}`}
                    >
                      {getStatusIcon(entry.status)}
                      {entry.status}
                    </span>
                  </td>

                  <td>
                    <button
                      className="import-delete-button"
                      onClick={() => handleDelete(entry.id)}
                      aria-label={`Delete ${entry.fileName}`}
                    >
                      <Trash2 size={16} />
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>

          {history.length === 0 && (
            <div className="imports-empty">
              <FileSpreadsheet size={32} />
              <h3>No import history</h3>
              <p>Your import activities will appear here.</p>
            </div>
          )}
        </div>
      </div>
    </div>
  );
}

export default Imports;
