import React, { useEffect, useState } from "react";
import {
  FileText,
  Download,
  CalendarDays,
  IndianRupee,
  ShoppingCart,
  Users,
  Package,
  FileSpreadsheet,
  AlertCircle,
} from "lucide-react";
import { toast } from "react-toastify";

import PageHeader from "../components/layout/PageHeader";
import Button from "../components/common/Button";
import "./Reports.css";
import analyticsService from "../services/analyticsService";
import productService from "../services/productService";
import transactionService from "../services/transactionService";
import { useBusiness } from "../context/BusinessContext";

const reports = [
  {
    id: 1,
    slug: "revenue-summary",
    title: "Revenue Summary",
    description: "Overview of revenue, profit and business growth.",
    category: "Financial",
    icon: IndianRupee,
  },
  {
    id: 2,
    slug: "sales-performance",
    title: "Sales Performance",
    description: "Detailed sales transactions and performance metrics.",
    category: "Sales",
    icon: ShoppingCart,
  },
  {
    id: 3,
    slug: "product-performance",
    title: "Product Performance",
    description: "Product-wise revenue, quantities and sales contribution.",
    category: "Products",
    icon: Package,
  },
  {
    id: 4,
    slug: "customer-analysis",
    title: "Customer Analysis",
    description: "Customer distribution, purchase activity and segments.",
    category: "Customers",
    icon: Users,
  },
];

function computeDateRange(label) {
  const today = new Date();
  const fmt = (d) => d.toISOString().slice(0, 10);
  if (label === "This Month") {
    return {
      startDate: fmt(new Date(today.getFullYear(), today.getMonth(), 1)),
      endDate: fmt(today),
    };
  }
  if (label === "Last Month") {
    const start = new Date(today.getFullYear(), today.getMonth() - 1, 1);
    const end = new Date(today.getFullYear(), today.getMonth(), 0);
    return { startDate: fmt(start), endDate: fmt(end) };
  }
  if (label === "Last 30 Days") {
    const start = new Date(today);
    start.setDate(today.getDate() - 29);
    return { startDate: fmt(start), endDate: fmt(today) };
  }
  if (label === "Last 90 Days") {
    const start = new Date(today);
    start.setDate(today.getDate() - 89);
    return { startDate: fmt(start), endDate: fmt(today) };
  }
  if (label === "This Year") {
    return {
      startDate: fmt(new Date(today.getFullYear(), 0, 1)),
      endDate: fmt(today),
    };
  }
  return { startDate: null, endDate: null };
}

function Reports() {
  const [dateRange, setDateRange] = useState("All Time");
  const [format, setFormat] = useState("PDF");
  const [categoryFilter, setCategoryFilter] = useState("All");
  const [productFilter, setProductFilter] = useState("All");
  const [regionFilter, setRegionFilter] = useState("All");
  const [filterOptions, setFilterOptions] = useState({
    categories: [],
    products: [],
    regions: [],
  });
  const [generatingSlug, setGeneratingSlug] = useState("");
  const [reportError, setReportError] = useState("");
  const { activeBusinessId, activeBusiness } = useBusiness();

  useEffect(() => {
    setCategoryFilter("All");
    setProductFilter("All");
    setRegionFilter("All");
    if (!activeBusinessId) {
      setFilterOptions({ categories: [], products: [], regions: [] });
      return;
    }
    const bizId = Number(activeBusinessId);
    Promise.all([
      productService.list(bizId).catch(() => []),
      transactionService.list(bizId).catch(() => []),
    ]).then(([prods, txns]) => {
      const catSet = new Set();
      const prodSet = new Set();
      const regSet = new Set();
      (prods || []).forEach((p) => {
        if (p.category) catSet.add(p.category);
        if (p.name) prodSet.add(p.name);
      });
      (txns || []).forEach((t) => {
        if (t.productName) prodSet.add(t.productName);
        if (t.region) regSet.add(t.region);
      });
      setFilterOptions({
        categories: Array.from(catSet).sort(),
        products: Array.from(prodSet).sort(),
        regions: Array.from(regSet).sort(),
      });
    });
  }, [activeBusinessId]);

  const handleGenerate = async (report) => {
    if (!activeBusinessId) {
      const msg = "Select a business before generating a report.";
      setReportError(msg);
      toast.error(msg);
      return;
    }
    setGeneratingSlug(report.slug);
    setReportError("");
    try {
      const { startDate, endDate } = computeDateRange(dateRange);
      const response = await analyticsService.exportReport(
        Number(activeBusinessId),
        report.slug,
        format.toLowerCase(),
        startDate,
        endDate,
        {
          category: categoryFilter,
          product: productFilter,
          region: regionFilter,
        }
      );

      const ext = format === "Excel" ? "xlsx" : format.toLowerCase();
      const disposition = response.headers?.["content-disposition"] || "";
      const match = disposition.match(/filename="?([^"]+)"?/i);
      const fileName = match?.[1] || `${report.slug}-${activeBusinessId}.${ext}`;

      const blob = new Blob([response.data], {
        type: response.headers?.["content-type"] || "application/octet-stream",
      });
      const url = URL.createObjectURL(blob);
      const link = document.createElement("a");
      link.href = url;
      link.download = fileName;
      link.click();
      URL.revokeObjectURL(url);
      toast.success(`${report.title} (${format}) downloaded.`);
    } catch (error) {
      let msg = "Unable to generate report.";
      if (error.response?.data instanceof Blob) {
        try {
          const parsed = JSON.parse(await error.response.data.text());
          msg = parsed.message || msg;
        } catch {
          // keep fallback
        }
      } else {
        msg = error.response?.data?.message || msg;
      }
      setReportError(msg);
      toast.error(msg);
    } finally {
      setGeneratingSlug("");
    }
  };

  return (
    <div className="reports-page">
      <PageHeader
        title="Reports"
        description="Generate and export financial, sales, product and customer reports."
      />

      {reportError && (
        <div className="ai-error-banner" role="alert">
          <AlertCircle size={16} />
          <span>{reportError}</span>
        </div>
      )}

      <div className="reports-summary">
        <div className="reports-summary-card">
          <div className="reports-summary-icon">
            <FileText size={21} />
          </div>
          <div>
            <span>Available Reports</span>
            <h3>04</h3>
          </div>
        </div>

        <div className="reports-summary-card">
          <div className="reports-summary-icon">
            <FileSpreadsheet size={21} />
          </div>
          <div>
            <span>Export Formats</span>
            <h3>PDF, Excel & CSV</h3>
          </div>
        </div>

        <div className="reports-summary-card">
          <div className="reports-summary-icon">
            <CalendarDays size={21} />
          </div>
          <div>
            <span>Reporting Period</span>
            <h3>{dateRange}</h3>
          </div>
        </div>
      </div>

      <section className="reports-section">
        <div className="reports-section-header">
          <div>
            <h3>Generate a Report</h3>
            <p>
              {activeBusiness
                ? `Exporting live database records for ${activeBusiness.name}.`
                : "Select a business workspace to generate a report."}
            </p>
          </div>
        </div>

        <div className="reports-filter-panel">
          <div className="reports-filter-field">
            <label htmlFor="report-date-range">Reporting Period</label>
            <select
              id="report-date-range"
              value={dateRange}
              onChange={(event) => setDateRange(event.target.value)}
            >
              <option value="All Time">All Time</option>
              <option value="This Month">This Month</option>
              <option value="Last Month">Last Month</option>
              <option value="Last 30 Days">Last 30 Days</option>
              <option value="Last 90 Days">Last 90 Days</option>
              <option value="This Year">This Year</option>
            </select>
          </div>

          <div className="reports-filter-field">
            <label htmlFor="report-format">Export Format</label>
            <select
              id="report-format"
              value={format}
              onChange={(event) => setFormat(event.target.value)}
            >
              <option value="PDF">PDF Document (.pdf)</option>
              <option value="Excel">Excel Spreadsheet (.xlsx)</option>
              <option value="CSV">CSV File (.csv)</option>
            </select>
          </div>

          <div className="reports-filter-field">
            <label htmlFor="report-category">Category</label>
            <select
              id="report-category"
              value={categoryFilter}
              onChange={(event) => setCategoryFilter(event.target.value)}
            >
              <option value="All">All Categories</option>
              {filterOptions.categories.map((cat) => (
                <option key={cat} value={cat}>{cat}</option>
              ))}
            </select>
          </div>

          <div className="reports-filter-field">
            <label htmlFor="report-product">Product</label>
            <select
              id="report-product"
              value={productFilter}
              onChange={(event) => setProductFilter(event.target.value)}
            >
              <option value="All">All Products</option>
              {filterOptions.products.map((prod) => (
                <option key={prod} value={prod}>{prod}</option>
              ))}
            </select>
          </div>

          <div className="reports-filter-field">
            <label htmlFor="report-region">Region</label>
            <select
              id="report-region"
              value={regionFilter}
              onChange={(event) => setRegionFilter(event.target.value)}
            >
              <option value="All">All Regions</option>
              {filterOptions.regions.map((reg) => (
                <option key={reg} value={reg}>{reg}</option>
              ))}
            </select>
          </div>
        </div>

        <div className="reports-grid">
          {reports.map((report) => {
            const Icon = report.icon;
            const isGenerating = generatingSlug === report.slug;

            return (
              <div className="report-card" key={report.id}>
                <div className="report-card-top">
                  <div className="report-icon">
                    <Icon size={21} />
                  </div>

                  <span className="report-category">
                    {report.category}
                  </span>
                </div>

                <h4>{report.title}</h4>
                <p>{report.description}</p>

                <div className="report-card-footer">
                  <span>Period: {dateRange}</span>

                  <Button
                    variant="primary"
                    loading={isGenerating}
                    disabled={!activeBusinessId || Boolean(generatingSlug)}
                    onClick={() => handleGenerate(report)}
                  >
                    <Download size={14} />
                    Generate {format}
                  </Button>
                </div>
              </div>
            );
          })}
        </div>
      </section>
    </div>
  );
}

export default Reports;
