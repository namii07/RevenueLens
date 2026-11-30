
import React, { useState } from "react";
import {
  FileText,
  Download,
  CalendarDays,
  IndianRupee,
  ShoppingCart,
  Users,
  Package,
  FileSpreadsheet,
} from "lucide-react";

import PageHeader from "../components/layout/PageHeader";
import Button from "../components/common/Button";
import "./Reports.css";

const reports = [
  {
    id: 1,
    title: "Revenue Summary",
    description: "Overview of revenue, profit and business growth.",
    category: "Financial",
    icon: IndianRupee,
    updated: "30 Nov 2026",
  },
  {
    id: 2,
    title: "Sales Performance",
    description: "Detailed sales transactions and performance metrics.",
    category: "Sales",
    icon: ShoppingCart,
    updated: "30 Nov 2026",
  },
  {
    id: 3,
    title: "Product Performance",
    description: "Product-wise revenue, quantities and sales contribution.",
    category: "Products",
    icon: Package,
    updated: "29 Nov 2026",
  },
  {
    id: 4,
    title: "Customer Analysis",
    description: "Customer distribution, purchase activity and segments.",
    category: "Customers",
    icon: Users,
    updated: "29 Nov 2026",
  },
];

function Reports() {
  const [dateRange, setDateRange] = useState("This Month");
  const [format, setFormat] = useState("PDF");

  const handleGenerate = (report) => {
    alert(
      `${report} report generation will be available after backend integration.`
    );
  };

  return (
    <div className="reports-page">
      <PageHeader
        title="Reports"
        description="Generate and manage reports to understand your business performance."
      />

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
            <h3>PDF & Excel</h3>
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
            <p>Choose a report type and customize its export settings.</p>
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
              <option value="PDF">PDF Document</option>
              <option value="Excel">Excel Spreadsheet</option>
            </select>
          </div>
        </div>

        <div className="reports-grid">
          {reports.map((report) => {
            const Icon = report.icon;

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
                  <span>
                    Updated {report.updated}
                  </span>

                  <Button
                    variant="primary"
                    onClick={() => handleGenerate(report.title)}
                  >
                    <Download size={14} />
                    Generate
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
