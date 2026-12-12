import React from 'react';

export default function KpiCard({ title, value, subtitle, icon: Icon, accent = 'text-cyan-400', loading = false }) {
  return (
    <div className="bg-slate-900 border border-slate-800 rounded-xl p-5 shadow-sm hover:border-slate-700 transition-colors">
      <div className="flex items-center justify-between">
        <span className="text-xs font-semibold uppercase tracking-wider text-slate-400">{title}</span>
        {Icon && (
          <div className="p-2 rounded-lg bg-slate-800/80 border border-slate-700/60">
            <Icon className={`w-4 h-4 ${accent}`} />
          </div>
        )}
      </div>
      <div className="mt-3 text-2xl font-bold text-white">
        {loading ? <div className="h-7 w-24 bg-slate-800 animate-pulse rounded" /> : value}
      </div>
      {subtitle && <div className="mt-1.5 text-xs text-slate-400">{subtitle}</div>}
    </div>
  );
}
