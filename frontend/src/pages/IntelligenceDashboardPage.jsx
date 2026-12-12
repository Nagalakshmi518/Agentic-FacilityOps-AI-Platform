import React, { useCallback, useEffect, useState } from 'react';
import { Activity, AlertTriangle, CheckCircle2, Cpu, Mail, Play, RefreshCw, XCircle } from 'lucide-react';
import { facilityService } from '../api/facilityService';
import { governanceService } from '../api/governanceService';
import { SAMPLE_AGENT_LOGS, SAMPLE_FACILITIES, SAMPLE_RECOMMENDATIONS } from '../api/sampleData';
import { SeverityBadge, StatusBadge } from '../components/common/Badges';
import DataTable from '../components/common/DataTable';
import KpiCard from '../components/common/KpiCard';
import { ErrorBanner, LoadingSpinner, PageHeader, SampleDataBanner } from '../components/common/StateFeedback';
import { useAuth } from '../context/AuthContext';
import { extractItems } from '../hooks/dataUtils';

const FIVE_AGENTS = ['ENERGY_AGENT', 'MAINTENANCE_AGENT', 'OCCUPANCY_AGENT', 'SECURITY_AGENT', 'COST_AGENT'];

export default function IntelligenceDashboardPage() {
  const { sampleMode, setSampleMode, hasRole } = useAuth();
  const [loading, setLoading] = useState(true);
  const [running, setRunning] = useState(false);
  const [error, setError] = useState('');
  const [facilities, setFacilities] = useState([]);
  const [selectedFacility, setSelectedFacility] = useState('');

  const [overview, setOverview] = useState(null);
  const [statuses, setStatuses] = useState([]);
  const [latestRun, setLatestRun] = useState(null);
  const [logs, setLogs] = useState([]);
  const [recs, setRecs] = useState([]);
  const [logPage, setLogPage] = useState(0);

  const loadSample = useCallback(() => {
    setSampleMode(true);
    setFacilities(SAMPLE_FACILITIES);
    setStatuses(FIVE_AGENTS.map((a) => ({ agentName: a, status: 'IDLE', attempts: 0, durationMs: 0 })));
    setOverview({
      facilitiesCount: SAMPLE_FACILITIES.length,
      openAlertsCount: 2,
      healthFormula: 'Clamp(100 - EnergyPenalty - MaintenancePenalty - OccupancyPenalty - SecurityPenalty - CostPenalty - OverlapPenalty, 0, 100)',
      emailNotificationConfig: { emailEnabled: false, smtpConfigured: false, recipientCount: 0 },
    });
    setLogs(SAMPLE_AGENT_LOGS);
    setRecs(SAMPLE_RECOMMENDATIONS);
    setError('');
  }, [setSampleMode]);

  const loadData = useCallback(async () => {
    if (sampleMode) {
      loadSample();
      setLoading(false);
      return;
    }
    setLoading(true);
    setError('');
    try {
      const [fRes, ovRes, stRes, logRes, recRes] = await Promise.all([
        facilityService.listFacilities({ page: 0, size: 100 }),
        governanceService.getIntelligenceOverview(selectedFacility || undefined),
        governanceService.getIntelligenceStatus(selectedFacility || undefined),
        governanceService.listAgentLogs({ page: 0, size: 50 }),
        governanceService.listRecommendations({ page: 0, size: 30 }),
      ]);
      setFacilities(extractItems(fRes));
      setOverview(ovRes.data);
      setStatuses(stRes.data?.statuses || []);
      setLogs(extractItems(logRes));
      setRecs(extractItems(recRes));
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [sampleMode, selectedFacility, loadSample]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const handleOrchestrate = async () => {
    setRunning(true);
    setError('');
    try {
      if (sampleMode) {
        setStatuses(FIVE_AGENTS.map((a) => ({ agentName: a, status: 'COMPLETED', attempts: 1, durationMs: 42 })));
        setLatestRun({
          averageFacilityHealthScore: 71.5,
          facilityReports: [{
            facilityName: facilities[0]?.name || 'Tower A',
            facilityHealthScore: 71.5,
            anomaliesIdentified: ['Sample Preview Mode active (real FastAPI orchestration runs when Spring Boot & FastAPI are online).'],
            overlappingIssues: ['ENERGY_MAINTENANCE_OVERLAP: Sample correlation preview'],
            alertsTriggered: 0,
          }],
        });
      } else {
        const res = await governanceService.orchestrateAgents(selectedFacility || undefined);
        setLatestRun(res.data);
        await loadData();
      }
    } catch (err) {
      setError(err.message);
    } finally {
      setRunning(false);
    }
  };

  const handleRecDecision = async (id, status) => {
    try {
      if (sampleMode) {
        setRecs((prev) => prev.map((r) => (r.id === id ? { ...r, status } : r)));
      } else {
        await governanceService.updateRecommendationStatus(id, status);
        await loadData();
      }
    } catch (err) {
      setError(err.message);
    }
  };

  const emailCfg = overview?.emailNotificationConfig;
  const activeReport = latestRun?.facilityReports?.[0];

  const logColumns = [
    { key: 'executedAt', label: 'Executed At', render: (l) => <span className="font-mono text-xs">{String(l.executedAt).slice(0, 19).replace('T', ' ')}</span> },
    { key: 'facilityName', label: 'Facility' },
    { key: 'agentName', label: 'Agent', render: (l) => <span className="font-mono text-xs text-cyan-400">{l.agentName}</span> },
    { key: 'executionStatus', label: 'Status', render: (l) => <StatusBadge status={l.executionStatus} /> },
    { key: 'durationMs', label: 'Duration', render: (l) => `${l.durationMs ?? 0} ms` },
    { key: 'summary', label: 'Summary', render: (l) => <span className="text-xs text-slate-300">{l.summary}</span> },
  ];

  return (
    <div>
      <PageHeader
        title="Central Facility Intelligence Engine"
        subtitle="Orchestrates all 5 AI agents via REST APIs with retry policies, overlap detection, health scoring & alert automation"
        action={
          <div className="flex flex-wrap items-center gap-2">
            <select
              value={selectedFacility}
              onChange={(e) => setSelectedFacility(e.target.value)}
              className="px-3 py-2 rounded-lg bg-slate-900 border border-slate-700 text-xs text-slate-200"
            >
              <option value="">All Facilities</option>
              {facilities.map((f) => <option key={f.id} value={f.id}>{f.name}</option>)}
            </select>
            <button
              type="button"
              onClick={loadData}
              className="inline-flex items-center gap-1.5 px-3 py-2 rounded-lg bg-slate-800 hover:bg-slate-700 text-xs text-slate-200 border border-slate-700"
            >
              <RefreshCw className="w-3.5 h-3.5" />
              Refresh
            </button>
            {hasRole('ADMIN', 'FACILITY_MANAGER') && (
              <button
                type="button"
                onClick={handleOrchestrate}
                disabled={running}
                className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg bg-cyan-500 hover:bg-cyan-400 disabled:opacity-50 text-slate-950 text-xs font-semibold"
              >
                <Play className="w-3.5 h-3.5" />
                {running ? 'Executing 5 Agents...' : 'Execute All 5 Agents'}
              </button>
            )}
          </div>
        }
      />

      <SampleDataBanner visible={sampleMode} />
      <ErrorBanner message={error} onRetry={loadData} onEnableSample={loadSample} />

      {loading ? (
        <LoadingSpinner />
      ) : (
        <>
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4 mb-6">
            <KpiCard
              title="Average Facility Health"
              value={latestRun ? `${latestRun.averageFacilityHealthScore} / 100` : '--'}
              subtitle="Documented multi-agent penalty score"
              icon={Activity}
              accent="text-emerald-400"
            />
            <KpiCard
              title="Open Alerts"
              value={overview?.openAlertsCount ?? '--'}
              subtitle="Automated across all 5 domains"
              icon={AlertTriangle}
              accent="text-amber-400"
            />
            <KpiCard
              title="Overlapping Issues"
              value={activeReport ? activeReport.overlappingIssues?.length ?? 0 : '--'}
              subtitle="Cross-agent correlations"
              icon={Cpu}
              accent="text-cyan-400"
            />
            <KpiCard
              title="SMTP Alert Email"
              value={emailCfg?.emailEnabled ? (emailCfg?.smtpConfigured ? 'ENABLED' : 'UNCONFIGURED') : 'DISABLED'}
              subtitle={`${emailCfg?.recipientCount ?? 0} configured recipient(s)`}
              icon={Mail}
              accent="text-violet-400"
            />
          </div>

          {/* 5-Agent Live Execution Status Matrix */}
          <div className="bg-slate-900 border border-slate-800 rounded-xl p-5 mb-6">
            <div className="flex items-center justify-between mb-3">
              <h2 className="text-sm font-semibold text-white">5-Agent Orchestration Status Tracker</h2>
              <span className="text-[11px] font-mono text-slate-400">{overview?.healthFormula}</span>
            </div>
            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-3">
              {(statuses.length > 0 ? statuses : FIVE_AGENTS.map((a) => ({ agentName: a, status: 'IDLE', attempts: 0, durationMs: 0 }))).map((s) => (
                <div key={`${s.facilityId || 'all'}-${s.agentName}`} className="p-3.5 rounded-lg bg-slate-950 border border-slate-800">
                  <div className="flex items-center justify-between mb-2">
                    <span className="font-mono text-xs text-cyan-400">{s.agentName}</span>
                    <StatusBadge status={s.status} />
                  </div>
                  <div className="text-xs text-slate-400">
                    Attempts: <span className="text-slate-200">{s.attempts}</span> • {s.durationMs} ms
                  </div>
                  {s.errorMessage && <div className="mt-1 text-[11px] text-red-300 truncate">{s.errorMessage}</div>}
                </div>
              ))}
            </div>
          </div>

          {activeReport && (
            <div className="grid grid-cols-1 lg:grid-cols-2 gap-6 mb-6">
              <div className="bg-slate-900 border border-amber-500/30 rounded-xl p-5">
                <h3 className="text-sm font-semibold text-amber-300 mb-3">Overlapping Operational Issues ({activeReport.facilityName})</h3>
                <ul className="space-y-2 text-xs text-slate-200">
                  {(activeReport.overlappingIssues || []).map((item, idx) => (
                    <li key={idx} className="p-2.5 rounded bg-slate-950 border border-slate-800">{item}</li>
                  ))}
                  {(!activeReport.overlappingIssues || activeReport.overlappingIssues.length === 0) && (
                    <li className="text-slate-400">No overlapping cross-agent operational issues detected.</li>
                  )}
                </ul>
              </div>

              <div className="bg-slate-900 border border-slate-800 rounded-xl p-5">
                <h3 className="text-sm font-semibold text-slate-100 mb-3">Detected Domain Anomalies</h3>
                <ul className="space-y-2 text-xs text-slate-200">
                  {(activeReport.anomaliesIdentified || []).map((item, idx) => (
                    <li key={idx} className="p-2.5 rounded bg-slate-950 border border-slate-800">{item}</li>
                  ))}
                  {(!activeReport.anomaliesIdentified || activeReport.anomaliesIdentified.length === 0) && (
                    <li className="text-slate-400">No anomalies detected across the 5 agents.</li>
                  )}
                </ul>
              </div>
            </div>
          )}

          {/* Priority Recommendations */}
          <div className="bg-slate-900 border border-slate-800 rounded-xl p-5 mb-6">
            <h3 className="text-sm font-semibold text-white mb-3">Prioritized Cross-Agent Recommendations</h3>
            <div className="space-y-2.5 max-h-72 overflow-y-auto pr-1">
              {recs.map((rec) => (
                <div key={rec.id} className="p-3.5 rounded-lg bg-slate-950 border border-slate-800 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                  <div>
                    <div className="flex items-center gap-2 mb-1">
                      <span className="font-mono text-xs text-cyan-400">{rec.agentName}</span>
                      <SeverityBadge severity={rec.priority} />
                      <StatusBadge status={rec.status} />
                      {rec.estimatedSavingsUsd > 0 && (
                        <span className="font-mono text-xs text-emerald-300">Est. ${Number(rec.estimatedSavingsUsd).toFixed(2)}</span>
                      )}
                    </div>
                    <div className="text-sm font-medium text-white">{rec.title}</div>
                    <div className="text-xs text-slate-400">{rec.recommendationText}</div>
                  </div>
                  {hasRole('ADMIN', 'FACILITY_MANAGER') && rec.status === 'PENDING' && (
                    <div className="flex gap-2 shrink-0">
                      <button type="button" onClick={() => handleRecDecision(rec.id, 'ACCEPTED')} className="inline-flex items-center gap-1 px-2.5 py-1 rounded bg-emerald-500/20 text-emerald-300 text-xs border border-emerald-500/30">
                        <CheckCircle2 className="w-3.5 h-3.5" /> Accept
                      </button>
                      <button type="button" onClick={() => handleRecDecision(rec.id, 'DISMISSED')} className="inline-flex items-center gap-1 px-2.5 py-1 rounded bg-slate-800 text-slate-300 text-xs border border-slate-700">
                        <XCircle className="w-3.5 h-3.5" /> Dismiss
                      </button>
                    </div>
                  )}
                </div>
              ))}
            </div>
          </div>

          <DataTable columns={logColumns} rows={logs} page={logPage} pageSize={5} onPageChange={setLogPage} />
        </>
      )}
    </div>
  );
}
