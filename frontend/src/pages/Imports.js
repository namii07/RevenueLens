import React, { useCallback, useEffect, useRef, useState } from "react";
import {
  Upload,
  FileSpreadsheet,
  FileText,
  CheckCircle2,
  Clock,
  AlertCircle,
  Trash2,
  Download,
} from "lucide-react";
import { toast } from "react-toastify";

import PageHeader from "../components/layout/PageHeader";
import Button from "../components/common/Button";
import "./Imports.css";
import importService from "../services/importService";
import { useBusiness } from "../context/BusinessContext";

function Imports() {
  const fileInputRef = useRef(null);

  const { activeBusinessId } = useBusiness();
  const [selectedFile, setSelectedFile] = useState(null);
  const [importType, setImportType] = useState("Sales");
  const [history, setHistory] = useState([]);
  const [isDragging, setIsDragging] = useState(false);
  const [uploading, setUploading] = useState(false);
  const [loading, setLoading] = useState(false);
  const [pageError, setPageError] = useState("");
  const [lastResult, setLastResult] = useState(null);

  const loadHistory = useCallback(async () => {
    if (!activeBusinessId) {
      setHistory([]);
      return;
    }
    setLoading(true);
    setPageError("");
    try {
      const items = await importService.list(Number(activeBusinessId));
      setHistory(Array.isArray(items) ? items : []);
    } catch (error) {
      setPageError(
        error.response?.data?.message || "Unable to load import history."
      );
    } finally {
      setLoading(false);
    }
  }, [activeBusinessId]);

  useEffect(() => {
    setLastResult(null);
    loadHistory();
  }, [loadHistory]);

  const handleFile = (file) => {
    if (!file) return;

    const validExtensions = [".csv", ".xls", ".xlsx"];
    const fileName = file.name.toLowerCase();

    const isValid = validExtensions.some((extension) =>
      fileName.endsWith(extension)
    );

    if (!isValid) {
      toast.error("Please select a CSV, XLS or XLSX file.");
      return;
    }

    setPageError("");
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

  const handleImport = async () => {
    if (!activeBusinessId) {
      setPageError("Select a business before importing.");
      return;
    }
    if (!selectedFile) {
      setPageError("Please select a CSV or Excel file first.");
      return;
    }
    setUploading(true);
    setPageError("");
    try {
      const result = await importService.upload(
        Number(activeBusinessId),
        selectedFile,
        importType
      );
      setLastResult(result);
      if (result.status === "COMPLETED") {
        toast.success(result.message || "Data imported successfully.");
      } else if (result.status === "PARTIAL") {
        toast.warning(result.message || "Import completed with some row errors.");
      } else {
        toast.error(result.message || "Import failed.");
      }
      await loadHistory();
      setSelectedFile(null);
      if (fileInputRef.current) fileInputRef.current.value = "";
    } catch (error) {
      const msg = error.response?.data?.message || "Unable to import file.";
      setPageError(msg);
      toast.error(msg);
    } finally {
      setUploading(false);
    }
  };

  const handleDownloadTemplate = async () => {
    try {
      const blob = await importService.downloadTemplate(importType);
      const url = URL.createObjectURL(blob);
      const link = document.createElement("a");
      link.href = url;
      link.download = `revenuelens_${importType.toLowerCase()}_template.csv`;
      link.click();
      URL.revokeObjectURL(url);
    } catch (error) {
      toast.error("Unable to download CSV template.");
    }
  };

  const handleDelete = async (id) => {
    if (!window.confirm("Remove this import record?")) return;
    try {
      await importService.remove(id);
      setHistory((previous) => previous.filter((entry) => entry.id !== id));
      toast.success("Import record deleted.");
    } catch (error) {
      const msg = error.response?.data?.message || "Unable to delete import record.";
      setPageError(msg);
      toast.error(msg);
    }
  };

  const formatDate = (value) => {
    if (!value) return "—";
    const d = new Date(value);
    if (Number.isNaN(d.getTime())) return String(value);
    return d.toLocaleString("en-IN", {
      day: "2-digit",
      month: "short",
      year: "numeric",
      hour: "2-digit",
      minute: "2-digit",
    });
  };

  const normalizeStatus = (status) => String(status || "PENDING").toUpperCase();

  const completedCount = history.filter(
    (entry) => normalizeStatus(entry.status) === "COMPLETED"
  ).length;

  const failedCount = history.filter(
    (entry) => normalizeStatus(entry.status) === "FAILED"
  ).length;

  const totalRecords = history.reduce(
    (total, entry) => total + Number(entry.totalRows || 0),
    0
  );

  const getStatusIcon = (status) => {
    const normalized = normalizeStatus(status);
    if (normalized === "COMPLETED") {
      return <CheckCircle2 size={15} />;
    }
    if (normalized === "PROCESSING" || normalized === "PENDING") {
      return <Clock size={15} />;
    }
    return <AlertCircle size={15} />;
  };

  return (
    <div className="imports-page">
      <PageHeader
        title="Data Imports"
        description="Upload sales, products and customer data using CSV or Excel files."
        action={
          <Button variant="secondary" onClick={handleDownloadTemplate}>
            <Download size={16} />
            Download {importType} Template
          </Button>
        }
      />

      {pageError && (
        <div className="ai-error-banner" role="alert">
          <AlertCircle size={16} />
          <span>{pageError}</span>
        </div>
      )}

      <div className="imports-summary">
        <div className="import-summary-card">
          <span>Total Rows Processed</span>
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
          <p>Import your business data into RevenueLens with automatic validation and duplicate protection.</p>
        </div>

        <div className="import-type-field">
          <label className="form-label" htmlFor="import-type-select">Select import type</label>

          <select
            id="import-type-select"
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
              onClick={() => {
                setSelectedFile(null);
                if (fileInputRef.current) fileInputRef.current.value = "";
              }}
              aria-label="Remove selected file"
            >
              <Trash2 size={17} />
            </button>
          </div>
        )}

        <div className="import-upload-actions">
          <Button
            onClick={handleImport}
            disabled={!selectedFile || !activeBusinessId}
            loading={uploading}
          >
            <Upload size={16} />
            Start Import
          </Button>
        </div>

        {lastResult && (
          <div
            className="selected-import-file"
            style={{
              marginTop: "16px",
              flexDirection: "column",
              alignItems: "flex-start",
              gap: "8px",
              background: "#FAFBFA",
            }}
          >
            <strong>
              Import Summary ({lastResult.status}): {lastResult.successfulRows} succeeded, {lastResult.failedRows} failed out of {lastResult.totalRows} rows
            </strong>
            <span>{lastResult.message}</span>
            {lastResult.errorDetails && (
              <pre
                style={{
                  width: "100%",
                  margin: 0,
                  padding: "10px",
                  background: "#FFF7F7",
                  border: "1px solid #ECCCCC",
                  borderRadius: "6px",
                  color: "#8A4141",
                  fontSize: "11px",
                  whiteSpace: "pre-wrap",
                  maxHeight: "160px",
                  overflowY: "auto",
                }}
              >
                {lastResult.errorDetails}
              </pre>
            )}
          </div>
        )}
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
                <th>Details</th>
                <th>Action</th>
              </tr>
            </thead>

            <tbody>
              {history.map((entry) => {
                const statusLabel = normalizeStatus(entry.status);
                const statusClass =
                  statusLabel === "COMPLETED"
                    ? "completed"
                    : statusLabel === "FAILED"
                    ? "failed"
                    : "processing";

                return (
                  <tr key={entry.id}>
                    <td>
                      <div className="import-file-name">
                        {String(entry.fileName || "").toLowerCase().endsWith(".csv") ? (
                          <FileText size={17} />
                        ) : (
                          <FileSpreadsheet size={17} />
                        )}
                        <strong>{entry.fileName}</strong>
                      </div>
                    </td>

                    <td>{entry.importType || "Sales"}</td>
                    <td>{formatDate(entry.importedAt)}</td>
                    <td>{Number(entry.totalRows || 0)}</td>
                    <td className="import-success-count">
                      {Number(entry.successfulRows || 0)}
                    </td>
                    <td className="import-failed-count">
                      {Number(entry.failedRows || 0)}
                    </td>

                    <td>
                      <span className={`import-status ${statusClass}`}>
                        {getStatusIcon(entry.status)}
                        {statusLabel}
                      </span>
                    </td>

                    <td title={entry.errorDetails || ""}>
                      {entry.errorDetails
                        ? entry.errorDetails.split("\n")[0].slice(0, 48) +
                          (entry.errorDetails.length > 48 ? "…" : "")
                        : "—"}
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
                );
              })}
            </tbody>
          </table>

          {!loading && history.length === 0 && (
            <div className="imports-empty">
              <FileSpreadsheet size={32} />
              <h3>No import history</h3>
              <p>Your import activities will appear here.</p>
            </div>
          )}

          {loading && (
            <div className="imports-empty">
              <p>Loading import history…</p>
            </div>
          )}
        </div>
      </div>
    </div>
  );
}

export default Imports;
