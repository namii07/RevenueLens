
import React from "react";
import {
  ResponsiveContainer,
  BarChart,
  Bar,
  XAxis,
  YAxis,
  CartesianGrid,
  Tooltip,
} from "recharts";

const formatCurrency = (value) =>
  new Intl.NumberFormat("en-IN", {
    style: "currency",
    currency: "INR",
    maximumFractionDigits: 0,
  }).format(value);

function ProductChart({ data = [] }) {
  return (
    <ResponsiveContainer width="100%" height="100%">
      <BarChart
        data={data}
        margin={{ top: 10, right: 10, left: 5, bottom: 0 }}
      >
        <CartesianGrid
          stroke="#E7EBEE"
          strokeDasharray="3 3"
          vertical={false}
        />

        <XAxis
          dataKey="name"
          axisLine={false}
          tickLine={false}
          tick={{ fill: "#647C8E", fontSize: 10 }}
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

        <Bar
          dataKey="revenue"
          name="Revenue"
          fill="#647C8E"
          radius={[5, 5, 0, 0]}
          barSize={28}
        />
      </BarChart>
    </ResponsiveContainer>
  );
}

export default ProductChart;
