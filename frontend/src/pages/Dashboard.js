import React, { useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  Wallet,
  TrendingUp,
  ShoppingCart,
  Users,
  ArrowUpRight,
  ArrowDownRight,
  Building2,
  Package,
  ChevronRight,
  AlertCircle,
  Boxes,
  Receipt,
} from "lucide-react";
import {
  ResponsiveContainer,
  AreaChart,
  Area,
  BarChart,
  Bar,
  PieChart,
  Pie,
  Cell,
  XAxis,
  YAxis,
  CartesianGrid,
  Tooltip,
  Legend,
} from "recharts";

import "./Dashboard.css";
import analyticsService from "../services/analyticsService";
import transactionService from "../services/transactionService";
import { useBusiness } from "../context/BusinessContext";

const dateRangeOptions = [
  "All Time",
  "This Month",
  "Last Month",
  "Last 30 Days",
  "Last 90 Days",
  "This Year",
];

function resolveDateRange(label) {
  const today = new Date();
  const fmt = (d) => d.toISOString().slice(0, 10);
  if (label === "This Month") {
    return {
      filtered: true,
      startDate: fmt(new Date(today.getFullYear(), today.getMonth(), 1)),
      endDate: fmt(today),
    };
  }
  if (label === "Last Month") {
    const start = new Date(today.getFullYear(), today.getMonth() - 1, 1);
    const end = new Date(today.getFullYear(), today.getMonth(), 0);
    return { filtered: true, startDate: fmt(start), endDate: fmt(end) };
  }
  if (label === "Last 30 Days") {
    const start = new Date(today);
    start.setDate(today.getDate() - 29);
    return { filtered: true, startDate: fmt(start), endDate: fmt(today) };
  }
  if (label === "Last 90 Days") {
    const start = new Date(today);
    start.setDate(today.getDate() - 89);
    return { filtered: true, startDate: fmt(start), endDate: fmt(today) };
  }
  if (label === "This Year") {
    return {
      filtered: true,
      startDate: fmt(new Date(today.getFullYear(), 0, 1)),
      endDate: fmt(today),
    };
  }
  return { filtered: false, startDate: "2000-01-01", endDate: fmt(today) };
}

const formatCurrency = (value) =>
  new Intl.NumberFormat("en-IN", {
    style: "currency",
    currency: "INR",
    maximumFractionDigits: 0,
  }).format(value);

function Dashboard() {
  const navigate = useNavigate();
  const [dateRange, setDateRange] = useState("All Time");
  const [isLoading, setIsLoading] = useState(true);
  const [summary, setSummary] = useState(null);
  const [trend, setTrend] = useState([]);
  const [topProducts, setTopProducts] = useState([]);
  const [regionalData, setRegionalData] = useState([]);
  const [recentTransactions, setRecentTransactions] = useState([]);
  const [dashboardError, setDashboardError] = useState("");
  const { activeBusinessId, activeBusiness } = useBusiness();

  useEffect(() => {
    if (!activeBusinessId) {
      setIsLoading(false);
      setSummary(null);
      setTrend([]);
      setTopProducts([]);
      setRegionalData([]);
      setRecentTransactions([]);
      return;
    }

    const businessId = Number(activeBusinessId);
    const range = resolveDateRange(dateRange);

    setIsLoading(true);
    setDashboardError("");
    Promise.all([
      range.filtered
        ? analyticsService.dashboardFiltered(businessId, range.startDate, range.endDate)
        : analyticsService.dashboard(businessId),
      analyticsService.revenueTrend(businessId, range.startDate, range.endDate),
      range.filtered
        ? analyticsService.productsFiltered(businessId, range.startDate, range.endDate)
        : analyticsService.products(businessId),
      range.filtered
        ? analyticsService.regionsFiltered(businessId, range.startDate, range.endDate)
        : analyticsService.regions(businessId),
      transactionService.list(businessId),
    ])
      .then(([dashboardSummary, revenueTrend, products, regions, transactions]) => {
        setSummary(dashboardSummary);
        setTrend(
          (revenueTrend || []).map((item) => ({
            month: item.date,
            revenue: Number(item.revenue || 0),
            profit: Number(item.profit || 0),
            orders: Number(item.orders || 0),
          }))
        );
        setTopProducts(
          (products || []).slice(0, 5).map((item) => {
            const revenue = Number(item.totalRevenue || 0);
            const profit = Number(item.totalProfit || 0);
            const margin = revenue > 0 ? ((profit / revenue) * 100).toFixed(1) : "0.0";
            return {
              name: item.productName,
              revenue,
              profit,
              margin,
              units: Number(item.unitsSold || 0),
            };
          })
        );
        const regionColors = ["#47745B", "#647C8E", "#172B3A", "#C18A42", "#AAB5BD"];
        const totalOrders =
          (regions || []).reduce((s, r) => s + Number(r.totalOrders || 0), 0) || 1;
        setRegionalData(
          (regions || []).map((item, idx) => ({
            name: item.region || "Unknown",
            value: Math.round((Number(item.totalOrders || 0) / totalOrders) * 100),
            revenue: Number(item.totalRevenue || item.revenue || 0),
            color: regionColors[idx % regionColors.length],
          }))
        );
        setRecentTransactions(
          (transactions || []).slice(0, 5).map((t) => ({
            id: t.externalOrderId || t.id,
            customer: t.customerName || "—",
            date: t.transactionDate || "—",
            product: t.productName || "—",
            amount: Number(t.quantity || 0) * Number(t.unitPrice || 0),
            status: t.status || "Completed",
          }))
        );
      })
      .catch((error) =>
        setDashboardError(
          error.response?.data?.message || "Unable to load dashboard data."
        )
      )
      .finally(() => setIsLoading(false));
  }, [activeBusinessId, dateRange]);

  const stats = [
    {
      title: "Total Revenue",
      value: formatCurrency(Number(summary?.totalRevenue || 0)),
      change: `${dateRange}`,
      positive: true,
      accent: "revenue",
      icon: Wallet,
    },
    {
      title: "Total Profit",
      value: formatCurrency(Number(summary?.totalProfit || 0)),
      change: `${Number(summary?.profitMargin || 0).toFixed(2)}% margin`,
      positive: Number(summary?.totalProfit || 0) >= 0,
      accent: Number(summary?.totalProfit || 0) >= 0 ? "profit" : "negative",
      icon: TrendingUp,
    },
    {
      title: "Average Order Value",
      value: formatCurrency(Number(summary?.averageOrderValue || 0)),
      change: `${Number(summary?.totalOrders || 0).toLocaleString("en-IN")} orders`,
      positive: true,
      accent: "aov",
      icon: Receipt,
    },
    {
      title: "Total Orders",
      value: Number(summary?.totalOrders || 0).toLocaleString("en-IN"),
      change: `${Number(summary?.totalUnitsSold || 0).toLocaleString("en-IN")} units sold`,
      positive: true,
      accent: "orders",
      icon: ShoppingCart,
    },
    {
      title: "Active Customers",
      value: Number(summary?.totalCustomers || 0).toLocaleString("en-IN"),
      change: "Transacting customers",
      positive: true,
      accent: "customers",
      icon: Users,
    },
    {
      title: "Total Products",
      value: Number(summary?.totalProducts || 0).toLocaleString("en-IN"),
      change: "Catalog SKUs",
      positive: true,
      accent: "products",
      icon: Boxes,
    },
  ];

  const currencyTooltip = (value, name) => [
    formatCurrency(value),
    name === "Profit" ? "Profit" : "Revenue",
  ];

  const renderOverviewHeader = () => (
    <header className="dashboard-hero-header">
      <div className="dashboard-hero-title-group">
        <div className="dashboard-workspace-pill">
          <Building2 size={13} />
          <span>{activeBusiness ? activeBusiness.name : "No workspace selected"}</span>
          {activeBusiness?.industry && (
            <span className="dashboard-workspace-industry">{activeBusiness.industry}</span>
          )}
        </div>
        <h1>Business Overview</h1>
        <p>
          {activeBusiness
            ? "Live revenue, profitability, customer reach and order activity."
            : "Create or select a business workspace to view live revenue and analytics."}
        </p>
      </div>

      <div
        className="dashboard-segmented-filter"
        role="group"
        aria-label="Select date range"
      >
        {dateRangeOptions.map((range) => {
          const isActive = dateRange === range;
          return (
            <button
              key={range}
              type="button"
              aria-pressed={isActive}
              className={`dashboard-segment-btn ${isActive ? "active" : ""}`}
              onClick={() => setDateRange(range)}
            >
              {range}
            </button>
          );
        })}
      </div>
    </header>
  );

  if (isLoading) {
    return (
      <div className="dashboard-page">
        {renderOverviewHeader()}
        <div className="dashboard-loading" role="status" aria-label="Loading dashboard">
          <div className="dashboard-stats-grid">
            {[1, 2, 3, 4, 5, 6].map((item) => (
              <div key={item} className="dashboard-loading-card" />
            ))}
          </div>
          <div className="dashboard-overview-grid">
            <div className="dashboard-loading-panel" />
            <div className="dashboard-loading-panel" />
          </div>
        </div>
      </div>
    );
  }

  return (
    <div className="dashboard-page">
      {renderOverviewHeader()}

      {dashboardError && (
        <div className="ai-error-banner" role="alert">
          <AlertCircle size={16} />
          <span>{dashboardError}</span>
        </div>
      )}

      <section className="dashboard-stats-grid" aria-label="Key performance indicators">
        {stats.map((stat) => {
          const Icon = stat.icon;

          return (
            <article
              className={`dashboard-stat-card stat-accent-${stat.accent}`}
              key={stat.title}
            >
              <div className="stat-card-top">
                <span className="stat-card-title">{stat.title}</span>

                <div className={`stat-card-icon stat-icon-${stat.accent}`}>
                  <Icon size={18} strokeWidth={2} />
                </div>
              </div>

              <h3 className="stat-card-value">{stat.value}</h3>

              <div className="stat-card-footer">
                <span
                  className={`stat-card-change ${
                    stat.positive ? "positive" : "negative"
                  }`}
                >
                  {stat.positive ? (
                    <ArrowUpRight size={14} />
                  ) : (
                    <ArrowDownRight size={14} />
                  )}
                  <span>{stat.change}</span>
                </span>
              </div>
            </article>
          );
        })}
      </section>

      <section className="dashboard-overview-grid">
        <article className="dashboard-chart-card dashboard-revenue-card">
          <div className="dashboard-card-header">
            <div>
              <h3>Revenue Overview</h3>
              <p>Revenue and profit performance ({dateRange})</p>
            </div>

            <div className="dashboard-card-total">
              <span>Net revenue</span>
              <strong>{formatCurrency(Number(summary?.totalRevenue || 0))}</strong>
            </div>
          </div>

          <div className="dashboard-chart revenue-chart">
            {trend.length === 0 ? (
              <div className="dashboard-empty">No revenue data for this period.</div>
            ) : (
              <ResponsiveContainer width="100%" height="100%">
                <AreaChart
                  data={trend}
                  margin={{ top: 10, right: 12, left: 0, bottom: 0 }}
                >
                  <defs>
                    <linearGradient id="revenueFill" x1="0" y1="0" x2="0" y2="1">
                      <stop offset="0%" stopColor="#47745B" stopOpacity={0.16} />
                      <stop offset="100%" stopColor="#47745B" stopOpacity={0} />
                    </linearGradient>
                    <linearGradient id="profitFill" x1="0" y1="0" x2="0" y2="1">
                      <stop offset="0%" stopColor="#647C8E" stopOpacity={0.1} />
                      <stop offset="100%" stopColor="#647C8E" stopOpacity={0} />
                    </linearGradient>
                  </defs>

                  <CartesianGrid strokeDasharray="3 3" vertical={false} stroke="#E7EBEE" />

                  <XAxis
                    dataKey="month"
                    axisLine={false}
                    tickLine={false}
                    tick={{ fill: "#647C8E", fontSize: 11 }}
                  />

                  <YAxis
                    axisLine={false}
                    tickLine={false}
                    tick={{ fill: "#647C8E", fontSize: 11 }}
                    tickFormatter={(value) => `₹${(value / 1000).toFixed(0)}k`}
                  />

                  <Tooltip
                    formatter={currencyTooltip}
                    contentStyle={{
                      border: "1px solid #E7EBEE",
                      borderRadius: "8px",
                      fontSize: "12px",
                    }}
                  />

                  <Legend
                    iconType="circle"
                    iconSize={7}
                    wrapperStyle={{ fontSize: "11px", paddingTop: "12px" }}
                  />

                  <Area
                    type="monotone"
                    dataKey="revenue"
                    name="Revenue"
                    stroke="#47745B"
                    strokeWidth={2.5}
                    fill="url(#revenueFill)"
                    activeDot={{ r: 5 }}
                  />
                  <Area
                    type="monotone"
                    dataKey="profit"
                    name="Profit"
                    stroke="#647C8E"
                    strokeWidth={2}
                    fill="url(#profitFill)"
                  />
                </AreaChart>
              </ResponsiveContainer>
            )}
          </div>
        </article>

        <article className="dashboard-chart-card dashboard-region-card">
          <div className="dashboard-card-header">
            <div>
              <h3>Regional Performance</h3>
              <p>Order & revenue distribution</p>
            </div>
          </div>

          <div className="region-chart">
            {regionalData.length === 0 ? (
              <div className="dashboard-empty">No regional sales recorded.</div>
            ) : (
              <>
                <ResponsiveContainer width="100%" height="100%">
                  <PieChart>
                    <Pie
                      data={regionalData}
                      dataKey="value"
                      nameKey="name"
                      cx="50%"
                      cy="50%"
                      innerRadius={58}
                      outerRadius={82}
                      paddingAngle={3}
                      stroke="none"
                    >
                      {regionalData.map((region) => (
                        <Cell key={region.name} fill={region.color} />
                      ))}
                    </Pie>

                    <Tooltip
                      formatter={(value) => [`${value}%`, "Order Share"]}
                      contentStyle={{
                        border: "1px solid #E7EBEE",
                        borderRadius: "8px",
                        fontSize: "12px",
                      }}
                    />
                  </PieChart>
                </ResponsiveContainer>

                <div className="region-chart-center">
                  <strong>{formatCurrency(Number(summary?.totalRevenue || 0))}</strong>
                  <span>Total</span>
                </div>
              </>
            )}
          </div>

          <div className="region-list">
            {regionalData.map((region) => (
              <div className="region-row" key={region.name}>
                <div>
                  <span className="region-dot" style={{ background: region.color }} />
                  <span>{region.name}</span>
                </div>

                <strong>{region.value}%</strong>
              </div>
            ))}
          </div>
        </article>
      </section>

      <section className="dashboard-secondary-grid">
        <article className="dashboard-chart-card">
          <div className="dashboard-card-header">
            <div>
              <h3>Sales Performance</h3>
              <p>Daily order volume ({dateRange})</p>
            </div>
          </div>

          <div className="dashboard-chart sales-chart">
            {trend.length === 0 ? (
              <div className="dashboard-empty">No order volume recorded.</div>
            ) : (
              <ResponsiveContainer width="100%" height="100%">
                <BarChart
                  data={trend}
                  margin={{ top: 8, right: 8, left: -20, bottom: 0 }}
                >
                  <CartesianGrid strokeDasharray="3 3" vertical={false} stroke="#E7EBEE" />

                  <XAxis
                    dataKey="month"
                    axisLine={false}
                    tickLine={false}
                    tick={{ fill: "#647C8E", fontSize: 11 }}
                  />

                  <YAxis
                    allowDecimals={false}
                    axisLine={false}
                    tickLine={false}
                    tick={{ fill: "#647C8E", fontSize: 11 }}
                  />

                  <Tooltip
                    cursor={{ fill: "#F2F4F5" }}
                    contentStyle={{
                      border: "1px solid #E7EBEE",
                      borderRadius: "8px",
                      fontSize: "12px",
                    }}
                  />

                  <Bar
                    dataKey="orders"
                    name="Orders"
                    fill="#647C8E"
                    radius={[4, 4, 0, 0]}
                    maxBarSize={34}
                  />
                </BarChart>
              </ResponsiveContainer>
            )}
          </div>
        </article>

        <article className="dashboard-chart-card">
          <div className="dashboard-card-header">
            <div>
              <h3>Top-Performing Products</h3>
              <p>Ranked by total revenue</p>
            </div>

            <Package size={18} className="dashboard-header-icon" />
          </div>

          <div className="product-list">
            {topProducts.length === 0 ? (
              <div className="dashboard-empty">No product sales recorded yet.</div>
            ) : (
              topProducts.map((product, index) => (
                <div className="product-row" key={product.name}>
                  <span className="product-rank">{String(index + 1).padStart(2, "0")}</span>

                  <div className="product-info">
                    <strong>{product.name}</strong>
                    <span>{product.units} units sold</span>
                  </div>

                  <div className="product-result">
                    <strong>{formatCurrency(product.revenue)}</strong>
                    <span className={product.profit >= 0 ? "positive" : "negative"}>
                      {formatCurrency(product.profit)} ({product.margin}%)
                    </span>
                  </div>
                </div>
              ))
            )}
          </div>
        </article>
      </section>

      <section className="dashboard-transactions-section">
        <div className="dashboard-section-heading">
          <div>
            <h3>Recent Transactions</h3>
            <p>Latest recorded sales activity</p>
          </div>

          <button
            className="dashboard-view-all"
            type="button"
            onClick={() => navigate("/transactions")}
          >
            View all <ChevronRight size={15} />
          </button>
        </div>

        {recentTransactions.length === 0 ? (
          <div className="dashboard-empty">No recent transactions found.</div>
        ) : (
          <div className="dashboard-table-card">
            <div className="dashboard-table-wrapper">
              <table className="dashboard-table">
                <thead>
                  <tr>
                    <th>Transaction ID</th>
                    <th>Customer</th>
                    <th>Date</th>
                    <th>Product</th>
                    <th>Amount</th>
                    <th>Status</th>
                  </tr>
                </thead>

                <tbody>
                  {recentTransactions.map((transaction) => (
                    <tr key={transaction.id}>
                      <td className="transaction-id">{transaction.id}</td>
                      <td>{transaction.customer}</td>
                      <td>{transaction.date}</td>
                      <td>{transaction.product}</td>
                      <td className="transaction-amount">
                        {formatCurrency(transaction.amount)}
                      </td>
                      <td>
                        <span
                          className={`transaction-status ${transaction.status.toLowerCase()}`}
                        >
                          {transaction.status}
                        </span>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>
        )}
      </section>
    </div>
  );
}

export default Dashboard;
