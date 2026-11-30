
import React from "react";
import {
  ResponsiveContainer,
  AreaChart,
  Area,
  CartesianGrid,
  XAxis,
  YAxis,
  Tooltip,
} from "recharts";

const formatCurrency = (value) =>
  new Intl.NumberFormat("en-IN", {
    style: "currency",
    currency: "INR",
    maximumFractionDigits: 0,
  }).format(value);

function RevenueChart({ data = [] }) {
  return (
    <ResponsiveContainer width="100%" height="100%">
      <AreaChart
        data={data}
        margin={{ top: 10, right: 10, left: 5, bottom: 0 }}
      >
        <defs>
          <linearGradient
            id="revenueChartGradient"
            x1="0"
            y1="0"
            x2="0"
            y2="1"
          >
            <stop offset="5%" stopColor="#47745B" stopOpacity={0.2} />
            <stop offset="95%" stopColor="#47745B" stopOpacity={0} />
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
          tickFormatter={(value) => `₹${(value / 1000).toFixed(0)}k`}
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
          fill="url(#revenueChartGradient)"
        />
      </AreaChart>
    </ResponsiveContainer>
  );
}

export default RevenueChart;
