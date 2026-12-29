import React from "react";

export function Sparkline({ rows, type }) {
  const points = rows
    .filter((r) => r.type === type)
    .slice(0, 30)
    .reverse()
    .map((r) => Number(r.value));

  if (points.length < 2) {
    return <div className="chart-empty">Đang thu thập dữ liệu…</div>;
  }

  const min = Math.min(...points) - 1;
  const max = Math.max(...points) + 1;
  const line = points
    .map(
      (v, i) =>
        `${(i / (points.length - 1)) * 600},${110 - ((v - min) / (max - min)) * 90}`,
    )
    .join(" ");

  return (
    <svg className="sparkline" viewBox="0 0 600 130" preserveAspectRatio="none">
      <defs>
        <linearGradient id={"g" + type} x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor="#15803d" stopOpacity=".22" />
          <stop offset="100%" stopColor="#15803d" stopOpacity="0" />
        </linearGradient>
      </defs>
      {[25, 65, 105].map((y) => (
        <line
          key={y}
          x1="0"
          x2="600"
          y1={y}
          y2={y}
          stroke="#e4ebe4"
          strokeDasharray="4 5"
        />
      ))}
      <polygon
        points={"0,130 " + line + " 600,130"}
        fill={"url(#g" + type + ")"}
      />
      <polyline
        points={line}
        fill="none"
        stroke="#15803d"
        strokeWidth="2.5"
        vectorEffect="non-scaling-stroke"
      />
    </svg>
  );
}
