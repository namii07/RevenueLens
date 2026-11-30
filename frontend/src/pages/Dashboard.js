import React, { useEffect, useMemo, useState } from "react";
import {
  Wallet,
  TrendingUp,
  ShoppingCart,
  Users,
  ArrowUpRight,
  ArrowDownRight,
  CalendarDays,
  Package,
  ChevronRight,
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

import PageHeader from "../components/layout/PageHeader";
import "./Dashboard.css";

// Temporary dashboard data
const revenueData = [
  { month: "Jan", revenue: 52000, profit: 21400, sales: 78 },
  { month: "Feb", revenue: 61000, profit: 24800, sales: 86 },
  { month: "Mar", revenue: 58000, profit: 23200, sales: 82 },
  { month: "Apr", revenue: 69000, profit: 29100, sales: 94 },
  { month: "May", revenue: 66000, profit: 27800, sales: 91 },
  { month: "Jun", revenue: 78000, profit: 31900, sales: 108 },
  { month: "Jul", revenue: 82000, profit: 34200, sales: 114 },
  { month: "Aug", revenue: 76000, profit: 31100, sales: 106 },
  { month: "Sep", revenue: 89000, profit: 37600, sales: 125 },
  { month: "Oct", revenue: 96000, profit: 41200, sales: 139 },
  { month: "Nov", revenue: 91000, profit: 38900, sales: 132 },
  { month: "Dec", revenue: 106000, profit: 46600, sales: 153 },
];

const topProducts = [
  { name: "Enterprise Suite", revenue: 186400, units: 284, change: 18.2 },
  { name: "Analytics Pro", revenue: 148900, units: 226, change: 14.7 },
  { name: "Growth Package", revenue: 121600, units: 198, change: 9.4 },
  { name: "Business Essentials", revenue: 92400, units: 176, change: 5.8 },
  { name: "Data Connect", revenue: 68400, units: 142, change: -2.1 },
];

const regionalData = [
  { name: "South", value: 34, revenue: 292400, color: "#47745B" },
  { name: "West", value: 27, revenue: 232200, color: "#647C8E" },
  { name: "North", value: 22, revenue: 189200, color: "#172B3A" },
  { name: "East", value: 17, revenue: 146200, color: "#C18A42" },
];

const recentTransactions = [
  {
    id: "TXN-80421",
    customer: "Arun Kumar",
    date: "30 Nov 2026",
    product: "Enterprise Suite",
    amount: 42500,
    status: "Completed",
  },
  {
    id: "TXN-80420",
    customer: "Priya Sharma",
    date: "30 Nov 2026",
    product: "Analytics Pro",
    amount: 28400,
    status: "Completed",
  },
  {
    id: "TXN-80419",
    customer: "Rahul Nair",
    date: "29 Nov 2026",
    product: "Growth Package",
    amount: 35600,
    status: "Pending",
  },
  {
    id: "TXN-80418",
    customer: "Sneha Raj",
    date: "29 Nov 2026",
    product: "Business Essentials",
    amount: 16800,
    status: "Completed",
  },
  {
    id: "TXN-80417",
    customer: "Vikram Singh",
    date: "28 Nov 2026",
    product: "Data Connect",
    amount: 22150,
    status: "Refunded",
  },
];

const rangeFactors = {
  "This Month": 0.12,
  "Last Month": 0.11,
  "Last 30 Days": 0.13,
  "Last 90 Days": 0.34,
  "This Year": 1,
};

const formatCurrency = (value) =>
  new Intl.NumberFormat("en-IN", {
    style: "currency",
    currency: "INR",
    maximumFractionDigits: 0,
  }).format(value);

function Dashboard() {
  const [dateRange, setDateRange] = useState("This Month");
  const [isLoading, setIsLoading] = useState(true);

  useEffect(() => {
    const timer = window.setTimeout(() => setIsLoading(false), 450);
    return () => window.clearTimeout(timer);
  }, []);

  const factor = rangeFactors[dateRange];
  const filteredRevenueData = useMemo(() => {
    if (dateRange === "This Month" || dateRange === "Last Month" || dateRange === "Last 30 Days")
      return revenueData.slice(-6);
    if (dateRange === "Last 90 Days") return revenueData.slice(-3);
    return revenueData;
  }, [dateRange]);

  const stats = [
    {
      title: "Total Revenue",
      value: formatCurrency(Math.round(860000 * factor)),
      change: "+12.8%",
      positive: true,
      icon: Wallet,
    },
    {
      title: "Total Profit",
      value: formatCurrency(Math.round(342000 * factor)),
      change: "+18.5%",
      positive: true,
      icon: TrendingUp,
    },
    {
      title: "Total Sales",
      value: Math.round(1248 * factor).toLocaleString("en-IN"),
      change: "+8.2%",
      positive: true,
      icon: ShoppingCart,
    },
    {
      title: "Total Customers",
      value: Math.round(486 * factor).toLocaleString("en-IN"),
      change: "+6.4%",
      positive: true,
      icon: Users,
    },
  ];

  const currencyTooltip = (value, name) => [formatCurrency(value), name === "profit" ? "Profit" : "Revenue"];

  if (isLoading) {
    return (
      <div className="dashboard-page">
        <PageHeader
          title="Business Overview"
          description="Monitor your revenue, sales and business performance at a glance."
        />
        <div className="dashboard-loading" role="status" aria-label="Loading dashboard">
          <div className="dashboard-loading-grid">
            {[1, 2, 3, 4].map((item) => (
              <div key={item} className="dashboard-loading-card" />
            ))}
          </div>
        </div>
      </div>
    );
  }

  return (
    <div className="dashboard-page">
      <PageHeader
        title="Business Overview"
        description="Monitor your revenue, sales and business performance at a glance."
        action={
          <label className="dashboard-date-filter">
            <CalendarDays size={16} />
            <select
              value={dateRange}
              onChange={(event) => setDateRange(event.target.value)}
              aria-label="Select date range"
            >
              {Object.keys(rangeFactors).map((range) => (
                <option key={range}>{range}</option>
              ))}
            </select>
          </label>
        }
      />

      <section className="dashboard-stats-grid" aria-label="Key performance indicators">
        {stats.map((stat) => {
          const Icon = stat.icon;
          const ChangeIcon = stat.positive ? ArrowUpRight : ArrowDownRight;

          return (
            <article className="dashboard-stat-card" key={stat.title}>
              <div className="stat-card-top">
                <span className="stat-card-title">{stat.title}</span>

                <div className="stat-card-icon">
                  <Icon size={19} />
                </div>
              </div>

              <h3 className="stat-card-value">{stat.value}</h3>

              <div
                className={`stat-card-change ${
                  stat.positive ? "positive" : "negative"
                }`}
              >
                <ChangeIcon size={15} />
                <span>{stat.change}</span>
                <span className="stat-change-label">vs previous period</span>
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
              <p>Monthly revenue and profit performance</p>
            </div>

            <div className="dashboard-card-total">
              <span>Net revenue</span>
              <strong>{formatCurrency(860000)}</strong>
            </div>
          </div>

          <div className="dashboard-chart revenue-chart">
            <ResponsiveContainer width="100%" height="100%">
              <AreaChart
                data={filteredRevenueData}
                margin={{
                  top: 10,
                  right: 12,
                  left: 0,
                  bottom: 0,
                }}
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
                  tickFormatter={(value) => `₹${value / 1000}k`}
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
          </div>
        </article>

        <article className="dashboard-chart-card dashboard-region-card">
          <div className="dashboard-card-header">
            <div>
              <h3>Regional Performance</h3>
              <p>Revenue distribution</p>
            </div>
          </div>

          <div className="region-chart">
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
                  formatter={(value) => [`${value}%`, "Share"]}
                  contentStyle={{
                    border: "1px solid #E7EBEE",
                    borderRadius: "8px",
                    fontSize: "12px",
                  }}
                />
              </PieChart>
            </ResponsiveContainer>

            <div className="region-chart-center">
              <strong>₹8.6L</strong>
              <span>Total</span>
            </div>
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
              <p>Monthly sales volume</p>
            </div>
          </div>

          <div className="dashboard-chart sales-chart">
            <ResponsiveContainer width="100%" height="100%">
              <BarChart
                data={filteredRevenueData}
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
                  dataKey="sales"
                  name="Sales"
                  fill="#647C8E"
                  radius={[4, 4, 0, 0]}
                  maxBarSize={34}
                />
              </BarChart>
            </ResponsiveContainer>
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
            {topProducts.map((product, index) => (
              <div className="product-row" key={product.name}>
                <span className="product-rank">{String(index + 1).padStart(2, "0")}</span>

                <div className="product-info">
                  <strong>{product.name}</strong>
                  <span>{product.units} units sold</span>
                </div>

                <div className="product-result">
                  <strong>{formatCurrency(product.revenue)}</strong>
                  <span className={product.change >= 0 ? "positive" : "negative"}>
                    {product.change >= 0 ? "+" : ""}
                    {product.change}%
                  </span>
                </div>
              </div>
            ))}
          </div>
        </article>
      </section>

      <section className="dashboard-transactions-section">
        <div className="dashboard-section-heading">
          <div>
            <h3>Recent Transactions</h3>
            <p>Latest recorded sales activity</p>
          </div>

          <button className="dashboard-view-all" type="button">
            View all <ChevronRight size={15} />
          </button>
        </div>

        {recentTransactions.length === 0 ? (
          <div className="dashboard-empty">No recent transactions found.</div>
        ) : (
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
        )}
      </section>
    </div>
  );
}

export default Dashboard;
