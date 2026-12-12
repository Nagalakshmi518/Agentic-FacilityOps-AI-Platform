import React from 'react';

export function SeverityBadge({ severity }) {
  const styles = {
    CRITICAL: 'bg-red-500/20 text-red-300 border-red-500/40',
    URGENT: 'bg-red-500/20 text-red-300 border-red-500/40',
    HIGH: 'bg-orange-500/20 text-orange-300 border-orange-500/40',
    MEDIUM: 'bg-amber-500/20 text-amber-300 border-amber-500/40',
    WARNING: 'bg-amber-500/20 text-amber-300 border-amber-500/40',
    LOW: 'bg-emerald-500/20 text-emerald-300 border-emerald-500/40',
    INFO: 'bg-sky-500/20 text-sky-300 border-sky-500/40',
  };
  const cls = styles[severity] || 'bg-slate-800 text-slate-300 border-slate-700';
  return (
    <span className={`inline-flex items-center px-2.5 py-0.5 rounded-full text-xs font-medium border ${cls}`}>
      {severity || 'UNKNOWN'}
    </span>
  );
}

export function StatusBadge({ status }) {
  const styles = {
    ACTIVE: 'bg-emerald-500/20 text-emerald-300 border-emerald-500/40',
    OPERATIONAL: 'bg-emerald-500/20 text-emerald-300 border-emerald-500/40',
    COMPLETED: 'bg-emerald-500/20 text-emerald-300 border-emerald-500/40',
    RESOLVED: 'bg-emerald-500/20 text-emerald-300 border-emerald-500/40',
    APPLIED: 'bg-emerald-500/20 text-emerald-300 border-emerald-500/40',
    ACCEPTED: 'bg-cyan-500/20 text-cyan-300 border-cyan-500/40',
    ACKNOWLEDGED: 'bg-sky-500/20 text-sky-300 border-sky-500/40',
    IN_PROGRESS: 'bg-sky-500/20 text-sky-300 border-sky-500/40',
    PENDING: 'bg-amber-500/20 text-amber-300 border-amber-500/40',
    OPEN: 'bg-amber-500/20 text-amber-300 border-amber-500/40',
    MAINTENANCE: 'bg-amber-500/20 text-amber-300 border-amber-500/40',
    FAULT: 'bg-red-500/20 text-red-300 border-red-500/40',
    FAILED: 'bg-red-500/20 text-red-300 border-red-500/40',
    DISMISSED: 'bg-slate-700 text-slate-400 border-slate-600',
    CANCELLED: 'bg-slate-700 text-slate-400 border-slate-600',
    INACTIVE: 'bg-slate-700 text-slate-400 border-slate-600',
  };
  const cls = styles[status] || 'bg-slate-800 text-slate-300 border-slate-700';
  return (
    <span className={`inline-flex items-center px-2.5 py-0.5 rounded-full text-xs font-medium border ${cls}`}>
      {status || 'N/A'}
    </span>
  );
}

export function DataOriginBadge({ source }) {
  const isSample = String(source || '').startsWith('SAMPLE') || String(source || '').includes('SYNTHETIC');
  return (
    <span
      className={`inline-flex items-center px-2 py-0.5 rounded text-[11px] font-mono border ${
        isSample
          ? 'bg-amber-500/10 text-amber-300 border-amber-500/30'
          : 'bg-cyan-500/10 text-cyan-300 border-cyan-500/30'
      }`}
    >
      {source || 'UNSPECIFIED'}
    </span>
  );
}
