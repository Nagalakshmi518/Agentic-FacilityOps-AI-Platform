import React from 'react';
import { AlertCircle, Database, Loader2 } from 'lucide-react';

export function PageHeader({ title, subtitle, action }) {
  return (
    <div className="flex flex-col md:flex-row md:items-center md:justify-between gap-4 mb-6">
      <div>
        <h1 className="text-2xl font-bold text-white tracking-tight">{title}</h1>
        {subtitle && <p className="text-sm text-slate-400 mt-1">{subtitle}</p>}
      </div>
      {action && <div className="flex flex-wrap items-center gap-2">{action}</div>}
    </div>
  );
}

export function LoadingSpinner({ label = 'Loading facility telemetry...' }) {
  return (
    <div className="flex items-center justify-center py-12 text-slate-400 gap-3">
      <Loader2 className="w-5 h-5 animate-spin text-cyan-400" />
      <span className="text-sm">{label}</span>
    </div>
  );
}

export function ErrorBanner({ message, onRetry, onEnableSample }) {
  if (!message) return null;
  return (
    <div className="mb-5 p-4 rounded-xl bg-red-500/10 border border-red-500/30 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-3">
      <div className="flex items-start gap-2.5 text-sm text-red-200">
        <AlertCircle className="w-5 h-5 text-red-400 shrink-0 mt-0.5" />
        <span>{message}</span>
      </div>
      <div className="flex items-center gap-2 shrink-0">
        {onRetry && (
          <button
            onClick={onRetry}
            className="px-3 py-1.5 rounded-lg bg-red-500/20 hover:bg-red-500/30 text-xs font-medium text-red-200 border border-red-500/30"
          >
            Retry API
          </button>
        )}
        {onEnableSample && (
          <button
            onClick={onEnableSample}
            className="px-3 py-1.5 rounded-lg bg-amber-500/20 hover:bg-amber-500/30 text-xs font-medium text-amber-200 border border-amber-500/30"
          >
            Load Sample Preview
          </button>
        )}
      </div>
    </div>
  );
}

export function SampleDataBanner({ visible }) {
  if (!visible) return null;
  return (
    <div className="mb-5 px-4 py-2.5 rounded-xl bg-amber-500/10 border border-amber-500/30 flex items-center gap-2.5 text-xs text-amber-200">
      <Database className="w-4 h-4 text-amber-400 shrink-0" />
      <span>
        <strong>Sample Data Preview Mode:</strong> Displaying clearly labelled synthetic sample records while the Spring Boot backend is offline or in preview mode.
      </span>
    </div>
  );
}
