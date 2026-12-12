import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { Activity, Cpu, Plus, ShieldAlert, Wrench } from 'lucide-react';
import { facilityService } from '../api/facilityService';
import { operationsService } from '../api/operationsService';
import { SAMPLE_ASSETS, SAMPLE_FACILITIES, SAMPLE_MAINTENANCE, SAMPLE_WORK_ORDERS } from '../api/sampleData';
import { ChartCard, EquipmentHealthPieChart } from '../components/charts/FacilityCharts';
import { DataOriginBadge, SeverityBadge, StatusBadge } from '../components/common/Badges';
import DataTable from '../components/common/DataTable';
import FilterBar from '../components/common/FilterBar';
import { ErrorBanner, LoadingSpinner, PageHeader, SampleDataBanner } from '../components/common/StateFeedback';
import { useAuth } from '../context/AuthContext';
import { extractItems, matchesDateRange, matchesSearch } from '../hooks/dataUtils';

export default function MaintenancePage() {
  const { sampleMode, setSampleMode, hasRole } = useAuth();
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const [statusMsg, setStatusMsg] = useState('');
  const [facilities, setFacilities] = useState([]);
  const [assets, setAssets] = useState([]);
  const [records, setRecords] = useState([]);
  const [healthList, setHealthList] = useState([]);
  const [recommendations, setRecommendations] = useState([]);
  const [metrics, setMetrics] = useState(null);
  const [workOrders, setWorkOrders] = useState([]);

  const [search, setSearch] = useState('');
  const [facilityId, setFacilityId] = useState('');
  const [riskFilter, setRiskFilter] = useState('');
  const [startDate, setStartDate] = useState('');
  const [endDate, setEndDate] = useState('');
  const [page, setPage] = useState(0);

  const [showMaintForm, setShowMaintForm] = useState(false);
  const [maintForm, setMaintForm] = useState({
    assetId: '',
    airTempC: '26.5',
    temperatureC: '37.2',
    rotationalSpeedRpm: '1420',
    torqueNm: '54.0',
    toolWearMin: '185',
    vibrationMmS: '5.2',
  });

  const [showWoForm, setShowWoForm] = useState(false);
  const [woForm, setWoForm] = useState({ assetId: '', title: '', description: '', priority: 'HIGH', estimatedCostUsd: '450' });

  const loadSample = useCallback(() => {
    setSampleMode(true);
    setFacilities(SAMPLE_FACILITIES);
    setAssets(SAMPLE_ASSETS);
    setRecords(SAMPLE_MAINTENANCE);
    setWorkOrders(SAMPLE_WORK_ORDERS);
    setHealthList([]);
    setRecommendations([]);
    setMetrics(null);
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
      const [fRes, aRes, mRes, hRes, rRes, wRes, metRes] = await Promise.all([
        facilityService.listFacilities({ page: 0, size: 100 }),
        facilityService.listAssets({ page: 0, size: 100 }),
        operationsService.listMaintenanceRecords({ page: 0, size: 200 }),
        operationsService.getMaintenanceHealth(facilityId || undefined),
        operationsService.getMaintenanceRecommendations({ page: 0, size: 20 }),
        operationsService.listWorkOrders({ page: 0, size: 100 }),
        operationsService.getMaintenanceMetrics().catch(() => ({ data: null })),
      ]);
      setFacilities(extractItems(fRes));
      setAssets(extractItems(aRes));
      setRecords(extractItems(mRes));
      setHealthList(hRes.data || []);
      setRecommendations(extractItems(rRes));
      setWorkOrders(extractItems(wRes));
      setMetrics(metRes?.data || null);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [sampleMode, facilityId, loadSample]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const filteredRecords = useMemo(() => {
    return records.filter((r) => {
      if (facilityId && r.facilityId !== facilityId) return false;
      if (riskFilter && r.riskLevel !== riskFilter) return false;
      if (!matchesDateRange(r.recordedAt, startDate, endDate)) return false;
      return matchesSearch(r, search, ['assetTag', 'facilityName', 'maintenanceType', 'notes']);
    });
  }, [records, facilityId, riskFilter, startDate, endDate, search]);

  const healthPieData = useMemo(() => {
    const counts = { OPERATIONAL: 0, WARNING: 0, FAULT: 0 };
    assets
      .filter((a) => !facilityId || a.facilityId === facilityId)
      .forEach((a) => { counts[a.status] = (counts[a.status] || 0) + 1; });
    return [
      { name: 'Operational', value: counts.OPERATIONAL, color: '#34d399' },
      { name: 'Warning', value: counts.WARNING, color: '#fbbf24' },
      { name: 'Fault', value: counts.FAULT, color: '#f87171' },
    ].filter((x) => x.value > 0);
  }, [assets, facilityId]);

  const handleAnalyzeTelemetry = async (e) => {
    e.preventDefault();
    const asset = assets.find((a) => a.id === (maintForm.assetId || assets[0]?.id));
    if (!asset) return;
    const payload = {
      facilityId: asset.facilityId,
      assetId: asset.id,
      maintenanceType: 'PREDICTIVE',
      vibrationMmS: Number(maintForm.vibrationMmS),
      airTempC: Number(maintForm.airTempC),
      temperatureC: Number(maintForm.temperatureC),
      rotationalSpeedRpm: Number(maintForm.rotationalSpeedRpm),
      torqueNm: Number(maintForm.torqueNm),
      toolWearMin: Number(maintForm.toolWearMin),
      runtimeHours: 4500,
      productQualityTier: 1,
      dataSource: 'SYNTHETIC_IOT',
    };
    try {
      setBusy(true);
      setStatusMsg('');
      if (sampleMode) {
        setRecords((prev) => [{
          id: `m-${Date.now()}`,
          facilityName: asset.facilityName || 'Facility',
          assetTag: asset.assetTag,
          recordedAt: new Date().toISOString(),
          ruleHealthScore: 76.0,
          failureProbability: 0.25,
          riskLevel: 'MEDIUM',
          notes: 'Sample preview telemetry check.',
          ...payload,
        }, ...prev]);
        setStatusMsg('Sample Preview: Maintenance telemetry logged.');
      } else {
        const res = await operationsService.createMaintenanceRecord(payload);
        const rec = res.data?.record;
        setStatusMsg(`Analyzed ${asset.assetTag}: Risk=${rec?.riskLevel}, Rule Health=${rec?.ruleHealthScore}/100, ML Failure Prob=${((rec?.failureProbability || 0) * 100).toFixed(1)}%.`);
        await loadData();
      }
      setShowMaintForm(false);
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  };

  const handleCreateWorkOrder = async (e) => {
    e.preventDefault();
    const asset = assets.find((a) => a.id === (woForm.assetId || assets[0]?.id));
    if (!asset) return;
    const payload = {
      facilityId: asset.facilityId,
      assetId: asset.id,
      title: woForm.title,
      description: woForm.description,
      priority: woForm.priority,
      estimatedCostUsd: Number(woForm.estimatedCostUsd),
    };
    try {
      if (sampleMode) {
        setWorkOrders((prev) => [{
          id: `wo-${Date.now()}`,
          assetTag: asset.assetTag,
          workOrderNumber: `WO-2026-${prev.length + 10}`,
          status: 'OPEN',
          source: 'MANUAL',
          ...payload,
        }, ...prev]);
      } else {
        await operationsService.createWorkOrder(payload);
        await loadData();
      }
      setShowWoForm(false);
      setWoForm({ assetId: '', title: '', description: '', priority: 'HIGH', estimatedCostUsd: '450' });
    } catch (err) {
      setError(err.message);
    }
  };

  const handleUpdateWoStatus = async (id, status) => {
    try {
      if (sampleMode) {
        setWorkOrders((prev) => prev.map((w) => (w.id === id ? { ...w, status } : w)));
      } else {
        await operationsService.updateWorkOrderStatus(id, status);
        await loadData();
      }
    } catch (err) {
      setError(err.message);
    }
  };

  const columns = [
    { key: 'recordedAt', label: 'Recorded', render: (r) => <span className="font-mono text-xs">{String(r.recordedAt).slice(0, 16).replace('T', ' ')}</span> },
    { key: 'assetTag', label: 'Asset', render: (r) => <span className="font-semibold text-cyan-300">{r.assetTag}</span> },
    { key: 'ruleHealthScore', label: 'Rule Health (/100)', render: (r) => <span className="font-mono text-emerald-300">{r.ruleHealthScore ?? '--'}</span> },
    { key: 'failureProbability', label: 'ML Risk Prob', render: (r) => <span className="font-mono text-violet-300">{r.failureProbability != null ? `${(r.failureProbability * 100).toFixed(1)}%` : '--'}</span> },
    { key: 'rotationalSpeedRpm', label: 'RPM / Torque', render: (r) => <span className="text-xs font-mono">{r.rotationalSpeedRpm ?? '--'} / {r.torqueNm ?? '--'} Nm</span> },
    { key: 'toolWearMin', label: 'Wear (min)', render: (r) => r.toolWearMin ?? '--' },
    { key: 'riskLevel', label: 'Risk', render: (r) => <SeverityBadge severity={r.riskLevel} /> },
    { key: 'notes', label: 'Explainable Reasons', render: (r) => <span className="text-xs text-slate-300 max-w-xs truncate block">{r.notes}</span> },
    { key: 'dataSource', label: 'Source', render: (r) => <DataOriginBadge source={r.dataSource} /> },
  ];

  const selectedMetrics = metrics?.selected_model ? metrics?.model_comparison?.[metrics.selected_model]?.test : null;

  return (
    <div>
      <PageHeader
        title="Predictive Maintenance Agent"
        subtitle="Transparent Rule-Based Health Score (0-100) paired separately with AI4I 2020 ML Failure-Risk Probability"
        action={
          hasRole('ADMIN', 'FACILITY_MANAGER') && (
            <div className="flex flex-wrap gap-2">
              <button
                type="button"
                onClick={() => setShowMaintForm((v) => !v)}
                className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-lg bg-violet-500/20 hover:bg-violet-500/30 text-violet-200 text-xs font-semibold border border-violet-500/30"
              >
                <Activity className="w-4 h-4" />
                Analyze Equipment
              </button>
              <button
                type="button"
                onClick={() => setShowWoForm((v) => !v)}
                className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg bg-cyan-500 hover:bg-cyan-400 text-slate-950 text-xs font-semibold"
              >
                <Plus className="w-4 h-4" />
                Create Work Order
              </button>
            </div>
          )
        }
      />

      <SampleDataBanner visible={sampleMode} />
      <ErrorBanner message={error} onRetry={loadData} onEnableSample={loadSample} />
      {statusMsg && (
        <div className="mb-5 p-3 rounded-xl bg-emerald-500/10 border border-emerald-500/30 text-xs text-emerald-200 flex items-center gap-2">
          <Cpu className="w-4 h-4 text-emerald-400" />
          <span>{statusMsg}</span>
        </div>
      )}

      {metrics && (
        <div className="bg-slate-900 border border-slate-800 rounded-xl p-4 mb-6 text-xs flex flex-col sm:flex-row sm:items-center justify-between gap-2">
          <div>
            <span className="font-semibold text-cyan-300">Selected AI4I 2020 Model ({metrics.selected_model}):</span>{' '}
            <span className="font-mono text-slate-200">
              Precision: {selectedMetrics?.precision ?? '--'} | Recall: {selectedMetrics?.recall ?? '--'} | F1: {selectedMetrics?.f1 ?? '--'} | ROC-AUC: {selectedMetrics?.roc_auc ?? '--'}
            </span>
          </div>
          <span className="text-amber-300/90 flex items-center gap-1">
            <ShieldAlert className="w-3.5 h-3.5" />
            Probabilistic estimate only; does not guarantee failure.
          </span>
        </div>
      )}

      {showMaintForm && (
        <form onSubmit={handleAnalyzeTelemetry} className="bg-slate-900 border border-violet-500/30 rounded-xl p-5 mb-6 grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
          <div>
            <label className="block text-xs text-slate-400 mb-1">Equipment Asset</label>
            <select value={maintForm.assetId || assets[0]?.id || ''} onChange={(e) => setMaintForm({ ...maintForm, assetId: e.target.value })} className="w-full px-3 py-2 rounded-lg bg-slate-950 border border-slate-800 text-sm text-slate-100">
              {assets.map((a) => <option key={a.id} value={a.id}>{a.assetTag} — {a.name}</option>)}
            </select>
          </div>
          <div>
            <label className="block text-xs text-slate-400 mb-1">Air Temp (°C)</label>
            <input type="number" step="0.1" value={maintForm.airTempC} onChange={(e) => setMaintForm({ ...maintForm, airTempC: e.target.value })} className="w-full px-3 py-2 rounded-lg bg-slate-950 border border-slate-800 text-sm text-slate-100" required />
          </div>
          <div>
            <label className="block text-xs text-slate-400 mb-1">Process Temp (°C)</label>
            <input type="number" step="0.1" value={maintForm.temperatureC} onChange={(e) => setMaintForm({ ...maintForm, temperatureC: e.target.value })} className="w-full px-3 py-2 rounded-lg bg-slate-950 border border-slate-800 text-sm text-slate-100" required />
          </div>
          <div>
            <label className="block text-xs text-slate-400 mb-1">Rotational Speed (RPM)</label>
            <input type="number" value={maintForm.rotationalSpeedRpm} onChange={(e) => setMaintForm({ ...maintForm, rotationalSpeedRpm: e.target.value })} className="w-full px-3 py-2 rounded-lg bg-slate-950 border border-slate-800 text-sm text-slate-100" required />
          </div>
          <div>
            <label className="block text-xs text-slate-400 mb-1">Torque (Nm)</label>
            <input type="number" step="0.1" value={maintForm.torqueNm} onChange={(e) => setMaintForm({ ...maintForm, torqueNm: e.target.value })} className="w-full px-3 py-2 rounded-lg bg-slate-950 border border-slate-800 text-sm text-slate-100" required />
          </div>
          <div>
            <label className="block text-xs text-slate-400 mb-1">Tool Wear (min)</label>
            <input type="number" value={maintForm.toolWearMin} onChange={(e) => setMaintForm({ ...maintForm, toolWearMin: e.target.value })} className="w-full px-3 py-2 rounded-lg bg-slate-950 border border-slate-800 text-sm text-slate-100" required />
          </div>
          <div>
            <label className="block text-xs text-slate-400 mb-1">Vibration (mm/s)</label>
            <input type="number" step="0.1" value={maintForm.vibrationMmS} onChange={(e) => setMaintForm({ ...maintForm, vibrationMmS: e.target.value })} className="w-full px-3 py-2 rounded-lg bg-slate-950 border border-slate-800 text-sm text-slate-100" required />
          </div>
          <div className="flex items-end gap-2">
            <button type="submit" disabled={busy} className="px-4 py-2 rounded-lg bg-violet-500 text-white text-xs font-semibold">Run Analysis</button>
            <button type="button" onClick={() => setShowMaintForm(false)} className="px-4 py-2 rounded-lg bg-slate-800 text-slate-300 text-xs">Cancel</button>
          </div>
        </form>
      )}

      {showWoForm && (
        <form onSubmit={handleCreateWorkOrder} className="bg-slate-900 border border-cyan-500/30 rounded-xl p-5 mb-6 grid grid-cols-1 sm:grid-cols-2 gap-4">
          <div>
            <label className="block text-xs text-slate-400 mb-1">Asset</label>
            <select value={woForm.assetId || assets[0]?.id || ''} onChange={(e) => setWoForm({ ...woForm, assetId: e.target.value })} className="w-full px-3 py-2 rounded-lg bg-slate-950 border border-slate-800 text-sm text-slate-100">
              {assets.map((a) => <option key={a.id} value={a.id}>{a.assetTag} — {a.name}</option>)}
            </select>
          </div>
          <div>
            <label className="block text-xs text-slate-400 mb-1">Priority</label>
            <select value={woForm.priority} onChange={(e) => setWoForm({ ...woForm, priority: e.target.value })} className="w-full px-3 py-2 rounded-lg bg-slate-950 border border-slate-800 text-sm text-slate-100">
              <option value="LOW">LOW</option>
              <option value="MEDIUM">MEDIUM</option>
              <option value="HIGH">HIGH</option>
              <option value="URGENT">URGENT</option>
            </select>
          </div>
          <div>
            <label className="block text-xs text-slate-400 mb-1">Work Order Title</label>
            <input value={woForm.title} onChange={(e) => setWoForm({ ...woForm, title: e.target.value })} placeholder="e.g. Inspect Chiller Bearings" className="w-full px-3 py-2 rounded-lg bg-slate-950 border border-slate-800 text-sm text-slate-100" required />
          </div>
          <div>
            <label className="block text-xs text-slate-400 mb-1">Estimated Cost (USD)</label>
            <input type="number" step="1" value={woForm.estimatedCostUsd} onChange={(e) => setWoForm({ ...woForm, estimatedCostUsd: e.target.value })} className="w-full px-3 py-2 rounded-lg bg-slate-950 border border-slate-800 text-sm text-slate-100" required />
          </div>
          <div className="sm:col-span-2">
            <label className="block text-xs text-slate-400 mb-1">Description</label>
            <input value={woForm.description} onChange={(e) => setWoForm({ ...woForm, description: e.target.value })} placeholder="Maintenance scope..." className="w-full px-3 py-2 rounded-lg bg-slate-950 border border-slate-800 text-sm text-slate-100" required />
          </div>
          <div className="sm:col-span-2 flex gap-2">
            <button type="submit" className="px-4 py-2 rounded-lg bg-cyan-500 text-slate-950 text-xs font-semibold">Submit Work Order</button>
            <button type="button" onClick={() => setShowWoForm(false)} className="px-4 py-2 rounded-lg bg-slate-800 text-slate-300 text-xs">Cancel</button>
          </div>
        </form>
      )}

      <FilterBar
        searchValue={search}
        onSearchChange={(v) => { setSearch(v); setPage(0); }}
        searchPlaceholder="Search asset tag or explainable reason..."
        facilities={facilities}
        selectedFacility={facilityId}
        onFacilityChange={(v) => { setFacilityId(v); setPage(0); }}
        statusOptions={['LOW', 'MEDIUM', 'HIGH', 'CRITICAL']}
        selectedStatus={riskFilter}
        onStatusChange={(v) => { setRiskFilter(v); setPage(0); }}
        statusLabel="All Risk Levels"
        startDate={startDate}
        endDate={endDate}
        onStartDateChange={setStartDate}
        onEndDateChange={setEndDate}
        onReset={() => { setSearch(''); setFacilityId(''); setRiskFilter(''); setStartDate(''); setEndDate(''); setPage(0); }}
      />

      {loading ? (
        <LoadingSpinner />
      ) : (
        <>
          {healthList.length > 0 && (
            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4 mb-6">
              {healthList.map((h) => (
                <div key={h.assetId} className="bg-slate-900 border border-slate-800 rounded-xl p-4">
                  <div className="flex items-center justify-between mb-1">
                    <span className="font-mono text-xs text-cyan-400">{h.assetTag}</span>
                    <SeverityBadge severity={h.riskLevel} />
                  </div>
                  <div className="text-sm font-medium text-white truncate">{h.name}</div>
                  <div className="mt-2 flex items-center justify-between text-xs">
                    <span className="text-emerald-300 font-mono">Rule Health: {h.ruleHealthScore}/100</span>
                    <span className="text-violet-300 font-mono">ML Risk: {(h.mlFailureProbability * 100).toFixed(1)}%</span>
                  </div>
                </div>
              ))}
            </div>
          )}

          <div className="grid grid-cols-1 lg:grid-cols-3 gap-6 mb-6">
            <ChartCard title="Equipment Health Distribution" subtitle="Asset lifecycle status count" badge={<Wrench className="w-4 h-4 text-orange-400" />}>
              <EquipmentHealthPieChart data={healthPieData} />
            </ChartCard>

            <div className="lg:col-span-2 bg-slate-900 border border-slate-800 rounded-xl p-5">
              <h3 className="text-sm font-semibold text-slate-100 mb-3">Active Work Orders</h3>
              <div className="space-y-3 max-h-64 overflow-y-auto pr-1">
                {workOrders.map((wo) => (
                  <div key={wo.id} className="p-3.5 rounded-lg bg-slate-950 border border-slate-800 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                    <div>
                      <div className="flex items-center gap-2 mb-1">
                        <span className="font-mono text-xs text-cyan-400">{wo.workOrderNumber}</span>
                        <SeverityBadge severity={wo.priority} />
                        <StatusBadge status={wo.status} />
                        <span className="text-[11px] text-slate-500">{wo.source}</span>
                      </div>
                      <div className="text-sm font-medium text-slate-100">{wo.title}</div>
                      <div className="text-xs text-slate-400">{wo.description}</div>
                    </div>
                    {hasRole('ADMIN', 'FACILITY_MANAGER') && wo.status !== 'COMPLETED' && (
                      <div className="flex gap-2 shrink-0">
                        {wo.status === 'OPEN' && (
                          <button type="button" onClick={() => handleUpdateWoStatus(wo.id, 'IN_PROGRESS')} className="px-2.5 py-1.5 rounded bg-sky-500/20 text-sky-300 text-xs border border-sky-500/30">
                            Start
                          </button>
                        )}
                        <button type="button" onClick={() => handleUpdateWoStatus(wo.id, 'COMPLETED')} className="px-2.5 py-1.5 rounded bg-emerald-500/20 text-emerald-300 text-xs border border-emerald-500/30">
                          Complete
                        </button>
                      </div>
                    )}
                  </div>
                ))}
              </div>
            </div>
          </div>

          <div className="mb-6">
            <DataTable columns={columns} rows={filteredRecords} page={page} pageSize={5} onPageChange={setPage} />
          </div>

          {recommendations.length > 0 && (
            <div className="bg-slate-900 border border-slate-800 rounded-xl p-5">
              <h3 className="text-sm font-semibold text-slate-100 mb-3">Maintenance Scheduling Recommendations</h3>
              <div className="space-y-2.5">
                {recommendations.map((rec) => (
                  <div key={rec.id} className="p-3 rounded-lg bg-slate-950 border border-slate-800 flex items-center justify-between gap-4">
                    <div>
                      <div className="flex items-center gap-2 mb-1">
                        <span className="font-mono text-xs text-cyan-400">{rec.assetTag}</span>
                        <SeverityBadge severity={rec.priority} />
                        <span className="text-xs font-mono text-amber-300">{rec.scheduleWindow}</span>
                      </div>
                      <div className="text-sm font-medium text-white">{rec.title}</div>
                      <div className="text-xs text-slate-400">{rec.description}</div>
                    </div>
                  </div>
                ))}
              </div>
            </div>
          )}
        </>
      )}
    </div>
  );
}
