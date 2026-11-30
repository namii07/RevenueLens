
import React, { useState } from "react";
import {
  ResponsiveContainer,
  AreaChart,
  Area,
  BarChart,
  Bar,
  XAxis,
  YAxis,
  CartesianGrid,
  Tooltip,
  PieChart,
  Pie,
  Cell,
  Legend,
} from "recharts";

import {
  TrendingUp,
  IndianRupee,
  ShoppingBag,
  Users,
} from "lucide-react";

import PageHeader from "../components/layout/PageHeader";
import "./Analytics.css";

const revenueData = [
  { month: "Jan", revenue: 42000, profit: 14000 },
  { month: "Feb", revenue: 48000, profit: 17000 },
  { month: "Mar", revenue: 45000, profit: 15000 },
  { month: "Apr", revenue: 61000, profit: 22000 },
  { month: "May", revenue: 55000, profit: 19000 },
  { month: "Jun", revenue: 72000, profit: 28000 },
  { month: "Jul", revenue: 68000, profit: 25000 },
  { month: "Aug", revenue: 81000, profit: 32000 },
  { month: "Sep", revenue: 76000, profit: 29000 },
  { month: "Oct", revenue: 92000, profit: 38000 },
  { month: "Nov", revenue: 105000, profit: 44000 },
  { month: "Dec", revenue: 115000, profit: 49000 },
];

const productData = [
  { name: "Headphones", revenue: 85000 },
  { name: "Smart Watches", revenue: 72000 },
  { name: "Office Chairs", revenue: 61000 },
  { name: "Notebooks", revenue: 38000 },
  { name: "Accessories", revenue: 29000 },
];

const regionData = [
  { name: "Tamil Nadu", value: 35 },
  { name: "Karnataka", value: 25 },
  { name: "Kerala", value: 18 },
  { name: "Maharashtra", value: 14 },
  { name: "Others", value: 8 },
];

const pieColors = [
  "#172B3A",
  "#47745B",
  "#647C8E",
  "#C18A42",
  "#AAB5BD",
];

const formatCurrency = (value) =>
  new Intl.NumberFormat("en-IN", {
    style: "currency",
    currency: "INR",
    maximumFractionDigits: 0,
  }).format(value);

const currencyAxis = (value) =>
  `₹${(value / 1000).toFixed(0)}k`;

function Analytics() {
  const [dateRange, setDateRange] = useState("This Year");

  return (
    <div className="analytics-page">
      <PageHeader
        title="Analytics"
        description="Explore revenue trends and gain insights into your business performance."
      />

      <div className="analytics-toolbar">
        <span>Performance Overview</span>

        <select
          className="analytics-date-filter"
          value={dateRange}
          onChange={(event) => setDateRange(event.target.value)}
        >
          <option value="This Month">This Month</option>
          <option value="Last 30 Days">Last 30 Days</option>
          <option value="Last 90 Days">Last 90 Days</option>
          <option value="This Year">This Year</option>
        </select>
      </div>

      <div className="analytics-kpis">
        <div className="analytics-kpi-card">
          <div className="analytics-kpi-icon">
            <IndianRupee size={20} />
          </div>
          <span>Total Revenue</span>
          <h3>₹8,60,000</h3>
          <small className="positive-trend">
            <TrendingUp size={13} /> 12.8% growth
          </small>
        </div>

        <div className="analytics-kpi-card">
          <div className="analytics-kpi-icon">
            <TrendingUp size={20} />
          </div>
          <span>Total Profit</span>
          <h3>₹3,42,000</h3>
          <small className="positive-trend">
            <TrendingUp size={13} /> 9.4% growth
          </small>
        </div>

        <div className="analytics-kpi-card">
          <div className="analytics-kpi-icon">
            <ShoppingBag size={20} />
          </div>
          <span>Total Sales</span>
          <h3>1,248</h3>
          <small className="positive-trend">
            <TrendingUp size={13} /> 8.2% growth
          </small>
        </div>

        <div className="analytics-kpi-card">
          <div className="analytics-kpi-icon">
            <Users size={20} />
          </div>
          <span>Customers</span>
          <h3>486</h3>
          <small className="positive-trend">
            <TrendingUp size={13} /> 6.5% growth
          </small>
        </div>
      </div>

      <div className="analytics-chart-card revenue-analysis-card">
        <div className="analytics-chart-heading">
          <div>
            <h3>Revenue & Profit Trends</h3>
            <p>Monthly revenue and profit performance</p>
          </div>
          <span className="analytics-chart-period">{dateRange}</span>
        </div>

        <div className="analytics-chart">
          <ResponsiveContainer width="100%" height="100%">
            <AreaChart
              data={revenueData}
              margin={{ top: 10, right: 10, left: 10, bottom: 0 }}
            >
              <defs>
                <linearGradient
                  id="analyticsRevenueGradient"
                  x1="0"
                  y1="0"
                  x2="0"
                  y2="1"
                >
                  <stop
                    offset="5%"
                    stopColor="#47745B"
                    stopOpacity={0.22}
                  />
                  <stop
                    offset="95%"
                    stopColor="#47745B"
                    stopOpacity={0}
                  />
                </linearGradient>

                <linearGradient
                  id="analyticsProfitGradient"
                  x1="0"
                  y1="0"
                  x2="0"
                  y2="1"
                >
                  <stop
                    offset="5%"
                    stopColor="#647C8E"
                    stopOpacity={0.18}
                  />
                  <stop
                    offset="95%"
                    stopColor="#647C8E"
                    stopOpacity={0}
                  />
                </linearGradient>
              </defs>

              <CartesianGrid
                stroke="#E7EBEE"
                strokeDasharray="3 3"
                vertical={false}
              />

              <XAxis
                dataKey="month"
                axisLine={false}
                tickLine={false}
                tick={{ fill: "#647C8E", fontSize: 11 }}
              />

              <YAxis
                tickFormatter={currencyAxis}
                axisLine={false}
                tickLine={false}
                tick={{ fill: "#647C8E", fontSize: 10 }}
              />

              <Tooltip
                formatter={(value) => formatCurrency(value)}
              />

              <Area
                type="monotone"
                dataKey="revenue"
                name="Revenue"
                stroke="#47745B"
                strokeWidth={2.5}
                fill="url(#analyticsRevenueGradient)"
              />

              <Area
                type="monotone"
                dataKey="profit"
                name="Profit"
                stroke="#647C8E"
                strokeWidth={2}
                fill="url(#analyticsProfitGradient)"
              />

              <Legend />
            </AreaChart>
          </ResponsiveContainer>
        </div>
      </div>

      <div className="analytics-chart-grid">
        <div className="analytics-chart-card">
          <div className="analytics-chart-heading">
            <div>
              <h3>Product Performance</h3>
              <p>Revenue generated by product</p>
            </div>
          </div>

          <div className="analytics-chart product-performance-chart">
            <ResponsiveContainer width="100%" height="100%">
              <BarChart
                data={productData}
                layout="vertical"
                margin={{ top: 5, right: 20, left: 10, bottom: 5 }}
              >
                <CartesianGrid
                  stroke="#E7EBEE"
                  horizontal={false}
                />

                <XAxis
                  type="number"
                  tickFormatter={currencyAxis}
                  axisLine={false}
                  tickLine={false}
                  tick={{ fill: "#647C8E", fontSize: 10 }}
                />

                <YAxis
                  type="category"
                  dataKey="name"
                  width={95}
                  axisLine={false}
                  tickLine={false}
                  tick={{ fill: "#647C8E", fontSize: 10 }}
                />

                <Tooltip
                  formatter={(value) => formatCurrency(value)}
                />

                <Bar
                  dataKey="revenue"
                  name="Revenue"
                  fill="#47745B"
                  radius={[0, 5, 5, 0]}
                  barSize={19}
                />
              </BarChart>
            </ResponsiveContainer>
          </div>
        </div>

        <div className="analytics-chart-card">
          <div className="analytics-chart-heading">
            <div>
              <h3>Regional Distribution</h3>
              <p>Revenue contribution by region</p>
            </div>
          </div>

          <div className="analytics-chart region-performance-chart">
            <ResponsiveContainer width="100%" height="100%">
              <PieChart>
                <Pie
                  data={regionData}
                  dataKey="value"
                  nameKey="name"
                  cx="50%"
                  cy="45%"
                  outerRadius={85}
                  innerRadius={48}
                  paddingAngle={3}
                >
                  {regionData.map((entry, index) => (
                    <Cell
                      key={entry.name}
                      fill={pieColors[index]}
                    />
                  ))}
                </Pie>

                <Tooltip
                  formatter={(value) => `${value}%`}
                />

                <Legend
                  verticalAlign="bottom"
                  height={36}
                  iconType="circle"
                />
              </PieChart>
            </ResponsiveContainer>
          </div>
        </div>
      </div>
    </div>
  );
}

export default Analytics;
