import React, { useEffect, useMemo, useState } from "react";
import {
  ResponsiveContainer,
  AreaChart,
  Area,
  BarChart,
  Bar,
  LineChart,
  Line,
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
  AlertCircle,
  Repeat,
  Receipt,
} from "lucide-react";

import PageHeader from "../components/layout/PageHeader";
import "./Analytics.css";
import analyticsService from "../services/analyticsService";
import { useBusiness } from "../context/BusinessContext";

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

const currencyAxis = (value) => `₹${(value / 1000).toFixed(0)}k`;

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

function Analytics() {
  const { activeBusinessId, activeBusiness } = useBusiness();
  const [summary, setSummary] = useState(null);
  const [insights, setInsights] = useState(null);
  const [liveRevenueData, setLiveRevenueData] = useState([]);
  const [liveProductData, setLiveProductData] = useState([]);
  const [categoryData, setCategoryData] = useState([]);
  const [regionData, setRegionData] = useState([]);
  const [analyticsError, setAnalyticsError] = useState("");
  const [loading, setLoading] = useState(false);
  const [dateRange, setDateRange] = useState("All Time");

  useEffect(() => {
    if (!activeBusinessId) {
      setSummary(null);
      setInsights(null);
      setLiveRevenueData([]);
      setLiveProductData([]);
      setCategoryData([]);
      setRegionData([]);
      return;
    }

    const businessId = Number(activeBusinessId);
    const range = resolveDateRange(dateRange);
    setLoading(true);
    setAnalyticsError("");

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
      range.filtered
        ? analyticsService.categoriesFiltered(businessId, range.startDate, range.endDate)
        : analyticsService.categories(businessId),
      range.filtered
        ? analyticsService.insightsFiltered(businessId, range.startDate, range.endDate)
        : analyticsService.insights(businessId),
    ])
      .then(([dashboard, trend, products, regions, categories, bizInsights]) => {
        setSummary(dashboard);
        setInsights(bizInsights);
        setLiveRevenueData(
          (trend || []).map((item) => ({
            month: item.date,
            revenue: Number(item.revenue || 0),
            profit: Number(item.profit || 0),
          }))
        );
        setLiveProductData(
          (products || []).map((item) => ({
            name: item.productName,
            revenue: Number(item.totalRevenue || item.revenue || 0),
          }))
        );
        setCategoryData(
          (categories || []).map((item) => ({
            name: item.category || "General",
            revenue: Number(item.totalRevenue || 0),
            profit: Number(item.totalProfit || 0),
          }))
        );
        const totalRevenue =
          (regions || []).reduce((acc, r) => acc + Number(r.totalRevenue || r.revenue || 0), 0) || 1;
        setRegionData(
          (regions || []).map((item) => {
            const rev = Number(item.totalRevenue || item.revenue || 0);
            return {
              name: item.region || "General",
              value: Number(((rev / totalRevenue) * 100).toFixed(1)),
              revenue: rev,
              orders: Number(item.totalOrders || 0),
            };
          })
        );
      })
      .catch((error) =>
        setAnalyticsError(
          error.response?.data?.message || "Unable to load analytics."
        )
      )
      .finally(() => setLoading(false));
  }, [activeBusinessId, dateRange]);

  const formatGrowth = (val) => {
    if (val === null || val === undefined) return "No prior baseline";
    const num = Number(val);
    return `${num >= 0 ? "+" : ""}${num.toFixed(1)}% vs prior`;
  };

  // Aggregate daily records into monthly totals and project only if >= 3 historical months exist
  const forecastSeries = useMemo(() => {
    const monthlyMap = new Map();
    liveRevenueData.forEach((pt) => {
      if (!pt.month || String(pt.month).length < 7) return;
      const ym = String(pt.month).slice(0, 7);
      monthlyMap.set(ym, (monthlyMap.get(ym) || 0) + Number(pt.revenue || 0));
    });

    const sortedMonths = Array.from(monthlyMap.entries())
      .sort(([a], [b]) => a.localeCompare(b))
      .map(([period, actual]) => ({ period, actual: Number(actual.toFixed(2)), forecast: null }));

    if (sortedMonths.length < 3) {
      return { supported: false, count: sortedMonths.length, series: sortedMonths };
    }

    const n = sortedMonths.length;
    let sumX = 0;
    let sumY = 0;
    let sumXY = 0;
    let sumXX = 0;
    sortedMonths.forEach((item, idx) => {
      sumX += idx;
      sumY += item.actual;
      sumXY += idx * item.actual;
      sumXX += idx * idx;
    });
    const denom = n * sumXX - sumX * sumX;
    const slope = denom === 0 ? 0 : (n * sumXY - sumX * sumY) / denom;
    const intercept = (sumY - slope * sumX) / n;

    const series = sortedMonths.map((item, idx) => ({
      ...item,
      forecast: idx === n - 1 ? item.actual : null,
    }));

    const [lastYear, lastMonth] = sortedMonths[n - 1].period.split("-").map(Number);
    for (let step = 1; step <= 2; step += 1) {
      const d = new Date(lastYear, lastMonth - 1 + step, 1);
      const nextPeriod = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")} (Forecast)`;
      const projected = Math.max(0, Number((intercept + slope * (n - 1 + step)).toFixed(2)));
      series.push({ period: nextPeriod, actual: null, forecast: projected });
    }

    return { supported: true, count: sortedMonths.length, series };
  }, [liveRevenueData]);

  return (
    <div className="analytics-page">
      <PageHeader
        title="Analytics"
        description={
          activeBusiness
            ? `Deep revenue, category, regional and customer intelligence for ${activeBusiness.name}.`
            : "Explore revenue trends and gain insights into your business performance."
        }
      />

      {analyticsError && (
        <div className="ai-error-banner" role="alert">
          <AlertCircle size={16} />
          <span>{analyticsError}</span>
        </div>
      )}

      <div className="analytics-toolbar">
        <span>Performance Overview</span>

        <select
          className="analytics-date-filter"
          aria-label="Analytics date range"
          value={dateRange}
          onChange={(event) => setDateRange(event.target.value)}
        >
          <option value="All Time">All Time</option>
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
          <h3>{loading ? "Loading..." : formatCurrency(Number(summary?.totalRevenue || 0))}</h3>
          <small className="positive-trend">
            <TrendingUp size={13} /> MoM: {formatGrowth(insights?.momRevenueGrowthPercent)}
          </small>
        </div>

        <div className="analytics-kpi-card">
          <div className="analytics-kpi-icon">
            <TrendingUp size={20} />
          </div>
          <span>Total Profit</span>
          <h3>{loading ? "Loading..." : formatCurrency(Number(summary?.totalProfit || 0))}</h3>
          <small className="positive-trend">
            <TrendingUp size={13} /> {summary ? `${Number(summary.profitMargin || 0).toFixed(1)}% margin` : ""}
          </small>
        </div>

        <div className="analytics-kpi-card">
          <div className="analytics-kpi-icon">
            <Receipt size={20} />
          </div>
          <span>Average Order Value</span>
          <h3>{loading ? "Loading..." : formatCurrency(Number(summary?.averageOrderValue || 0))}</h3>
          <small className="positive-trend">
            <ShoppingBag size={13} /> {summary ? `${Number(summary.totalOrders || 0)} orders · ${Number(summary.totalUnitsSold || 0)} units` : ""}
          </small>
        </div>

        <div className="analytics-kpi-card">
          <div className="analytics-kpi-icon">
            <Repeat size={20} />
          </div>
          <span>Customer Retention & CLV</span>
          <h3>{loading ? "Loading..." : `${Number(insights?.returningCustomerPercentage || 0).toFixed(1)}%`}</h3>
          <small className="positive-trend">
            <Users size={13} /> Avg CLV: {formatCurrency(Number(insights?.customerLifetimeValue || 0))}
          </small>
        </div>
      </div>

      <div className="analytics-chart-card revenue-analysis-card">
        <div className="analytics-chart-heading">
          <div>
            <h3>Revenue & Profit Trends</h3>
            <p>
              QoQ Growth: {formatGrowth(insights?.qoqRevenueGrowthPercent)} · MoM Growth: {formatGrowth(insights?.momRevenueGrowthPercent)}
            </p>
          </div>
          <span className="analytics-chart-period">{dateRange}</span>
        </div>

        <div className="analytics-chart">
          {liveRevenueData.length === 0 ? (
            <div className="dashboard-empty">No revenue trend records for this period.</div>
          ) : (
            <ResponsiveContainer width="100%" height="100%">
              <AreaChart
                data={liveRevenueData}
                margin={{ top: 10, right: 10, left: 10, bottom: 0 }}
              >
                <defs>
                  <linearGradient id="analyticsRevenueGradient" x1="0" y1="0" x2="0" y2="1">
                    <stop offset="5%" stopColor="#47745B" stopOpacity={0.22} />
                    <stop offset="95%" stopColor="#47745B" stopOpacity={0} />
                  </linearGradient>
                  <linearGradient id="analyticsProfitGradient" x1="0" y1="0" x2="0" y2="1">
                    <stop offset="5%" stopColor="#647C8E" stopOpacity={0.18} />
                    <stop offset="95%" stopColor="#647C8E" stopOpacity={0} />
                  </linearGradient>
                </defs>

                <CartesianGrid stroke="#E7EBEE" strokeDasharray="3 3" vertical={false} />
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
                <Tooltip formatter={(value) => formatCurrency(value)} />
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
          )}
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
            {liveProductData.length === 0 ? (
              <div className="dashboard-empty">No product sales recorded.</div>
            ) : (
              <ResponsiveContainer width="100%" height="100%">
                <BarChart
                  data={liveProductData}
                  layout="vertical"
                  margin={{ top: 5, right: 20, left: 10, bottom: 5 }}
                >
                  <CartesianGrid stroke="#E7EBEE" horizontal={false} />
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
                  <Tooltip formatter={(value) => formatCurrency(value)} />
                  <Bar
                    dataKey="revenue"
                    name="Revenue"
                    fill="#47745B"
                    radius={[0, 5, 5, 0]}
                    barSize={19}
                  />
                </BarChart>
              </ResponsiveContainer>
            )}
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
            {regionData.length === 0 ? (
              <div className="dashboard-empty">No regional sales recorded.</div>
            ) : (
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
                        fill={pieColors[index % pieColors.length]}
                      />
                    ))}
                  </Pie>

                  <Tooltip
                    formatter={(value, name, props) => [
                      `${value}% (${formatCurrency(props?.payload?.revenue || 0)})`,
                      name,
                    ]}
                  />

                  <Legend verticalAlign="bottom" height={36} iconType="circle" />
                </PieChart>
              </ResponsiveContainer>
            )}
          </div>
        </div>
      </div>

      <div className="analytics-chart-grid" style={{ marginTop: "20px" }}>
        <div className="analytics-chart-card">
          <div className="analytics-chart-heading">
            <div>
              <h3>Category Performance</h3>
              <p>Revenue and profit by product category</p>
            </div>
          </div>

          <div className="analytics-chart product-performance-chart">
            {categoryData.length === 0 ? (
              <div className="dashboard-empty">No category data recorded.</div>
            ) : (
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={categoryData} margin={{ top: 5, right: 20, left: 10, bottom: 5 }}>
                  <CartesianGrid stroke="#E7EBEE" vertical={false} />
                  <XAxis dataKey="name" axisLine={false} tickLine={false} tick={{ fill: "#647C8E", fontSize: 11 }} />
                  <YAxis tickFormatter={currencyAxis} axisLine={false} tickLine={false} tick={{ fill: "#647C8E", fontSize: 10 }} />
                  <Tooltip formatter={(value) => formatCurrency(value)} />
                  <Legend />
                  <Bar dataKey="revenue" name="Revenue" fill="#172B3A" radius={[4, 4, 0, 0]} maxBarSize={34} />
                  <Bar dataKey="profit" name="Profit" fill="#47745B" radius={[4, 4, 0, 0]} maxBarSize={34} />
                </BarChart>
              </ResponsiveContainer>
            )}
          </div>
        </div>

        <div className="analytics-chart-card">
          <div className="analytics-chart-heading">
            <div>
              <h3>Customer Segmentation</h3>
              <p>Registered Individual vs Business customer base</p>
            </div>
          </div>

          <div className="analytics-chart region-performance-chart" style={{ display: "flex", flexDirection: "column", justifyContent: "center", gap: "16px" }}>
            {(insights?.customerSegments || []).map((seg) => (
              <div
                key={seg.segment}
                style={{
                  display: "flex",
                  justifyContent: "space-between",
                  alignItems: "center",
                  padding: "14px 16px",
                  border: "1px solid var(--color-border)",
                  borderRadius: "var(--radius-md)",
                  background: "#FAFBFA",
                }}
              >
                <div>
                  <strong style={{ display: "block", fontSize: "13px" }}>{seg.segment} Customers</strong>
                  <span style={{ fontSize: "11px", color: "var(--color-text-secondary)" }}>
                    Registered in workspace
                  </span>
                </div>
                <strong style={{ fontSize: "20px", color: "var(--color-navy)" }}>
                  {Number(seg.count || 0)}
                </strong>
              </div>
            ))}
            <div
              style={{
                display: "flex",
                justifyContent: "space-between",
                alignItems: "center",
                padding: "12px 16px",
                borderTop: "1px solid var(--color-border)",
                fontSize: "12px",
              }}
            >
              <span>Returning Customers (2+ orders)</span>
              <strong>{Number(insights?.returningCustomers || 0)} ({Number(insights?.returningCustomerPercentage || 0).toFixed(1)}%)</strong>
            </div>
          </div>
        </div>
      </div>

      <div className="analytics-chart-card revenue-analysis-card" style={{ marginTop: "20px" }}>
        <div className="analytics-chart-heading">
          <div>
            <h3>Monthly Revenue &amp; Trend Forecast</h3>
            <p>
              {forecastSeries.supported
                ? `Actual monthly revenue (${forecastSeries.count} months) vs linear-trend 2-month projection`
                : "Actual historical figures shown separately from forecasts (requires at least 3 monthly periods to project)."}
            </p>
          </div>
          <span className="analytics-chart-period">
            {forecastSeries.supported ? "Actual + Forecast" : "Actual Only"}
          </span>
        </div>

        <div className="analytics-chart">
          {!forecastSeries.supported ? (
            <div className="dashboard-empty">
              {forecastSeries.count === 0
                ? "No historical transaction months available for forecasting."
                : `Found ${forecastSeries.count} month(s) of history. Record transactions across at least 3 distinct months to unlock revenue forecasting.`}
            </div>
          ) : (
            <ResponsiveContainer width="100%" height="100%">
              <LineChart data={forecastSeries.series} margin={{ top: 10, right: 16, left: 10, bottom: 0 }}>
                <CartesianGrid stroke="#E7EBEE" strokeDasharray="3 3" vertical={false} />
                <XAxis dataKey="period" axisLine={false} tickLine={false} tick={{ fill: "#647C8E", fontSize: 11 }} />
                <YAxis tickFormatter={currencyAxis} axisLine={false} tickLine={false} tick={{ fill: "#647C8E", fontSize: 10 }} />
                <Tooltip formatter={(value) => (value == null ? "—" : formatCurrency(value))} />
                <Legend />
                <Line
                  type="monotone"
                  dataKey="actual"
                  name="Actual Revenue"
                  stroke="#172B3A"
                  strokeWidth={2.5}
                  dot={{ r: 4 }}
                  connectNulls={false}
                />
                <Line
                  type="monotone"
                  dataKey="forecast"
                  name="Forecasted Revenue"
                  stroke="#47745B"
                  strokeWidth={2.5}
                  strokeDasharray="6 4"
                  dot={{ r: 4 }}
                  connectNulls={true}
                />
              </LineChart>
            </ResponsiveContainer>
          )}
        </div>
      </div>
    </div>
  );
}

export default Analytics;
