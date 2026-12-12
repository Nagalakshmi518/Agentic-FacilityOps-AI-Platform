import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { Activity, Cpu, Droplets, Gauge, Plus, Sparkles, Zap } from 'lucide-react';
import { facilityService } from '../api/facilityService';
import { operationsService } from '../api/operationsService';
import { SAMPLE_ENERGY, SAMPLE_FACILITIES, SAMPLE_MONTHLY_ENERGY, SAMPLE_RECOMMENDATIONS } from '../api/sampleData';
import { ChartCard, DailyEnergyChart, MonthlyEnergyTrendChart } from '../components/charts/FacilityCharts';
import { DataOriginBadge, SeverityBadge, StatusBadge } from '../components/common/Badges';
import DataTable from '../components/common/DataTable';
import FilterBar from '../components/common/FilterBar';
import KpiCard from '../components/common/KpiCard';
import { ErrorBanner, LoadingSpinner, PageHeader, SampleDataBanner } from '../components/common/StateFeedback';
import { useAuth } from '../context/AuthContext';
import { extractItems, matchesDateRange, matchesSearch } from '../hooks/dataUtils';

export default function EnergyPage() {
  const { sampleMode, setSampleMode, hasRole } = useAuth();
  const [loading, setLoading] = useState(true);
  const [analyzing, setAnalyzing] = useState(false);
  const [error, setError] = useState('');
  const [statusMsg, setStatusMsg] = useState('');
  const [facilities, setFacilities] = useState([]);
  const [rows, setRows] = useState([]);
  const [recommendations, setRecommendations] = useState([]);
  const [report, setReport] = useState(null);
  const [metrics, setMetrics] = useState(null);
  const [forecastResult, setForecastResult] = useState(null);

  const [search, setSearch] = useState('');
  const [facilityId, setFacilityId] = useState('');
  const [anomalyFilter, setAnomalyFilter] = useState('');
  const [startDate, setStartDate] = useState('');
  const [endDate, setEndDate] = useState('');
  const [page, setPage] = useState(0);

  const [showForm, setShowForm] = useState(false);
  const [form, setForm] = useState({
    facilityId: '',
    zoneName: 'Central HVAC Plant',
    consumptionKwh: '175',
    peakDemandKw: '190',
    powerFactor: '0.94',
    waterM3: '14.5',
    hvacKwh: '122',
  });

  const loadSample = useCallback(() => {
    setSampleMode(true);
    setFacilities(SAMPLE_FACILITIES);
    setRows(SAMPLE_ENERGY);
    setRecommendations(SAMPLE_RECOMMENDATIONS.filter((r) => r.agentName.includes('COST') || r.agentName.includes('OCCUPANCY')));
    setReport({
      totalElectricityKwh: SAMPLE_ENERGY.reduce((s, r) => s + r.consumptionKwh, 0),
      totalWaterM3: 64.2,
      hvacSharePct: 68.5,
      anomaliesDetected: SAMPLE_ENERGY.filter((r) => r.anomalyDetected).length,
    });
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
      const [fRes, eRes, rRes, repRes, mRes] = await Promise.all([
        facilityService.listFacilities({ page: 0, size: 100 }),
        operationsService.listEnergyUsage({ page: 0, size: 200 }),
        operationsService.getEnergyRecommendations({ page: 0, size: 20 }),
        operationsService.getEnergyReport(facilityId || undefined),
        operationsService.getEnergyMetrics().catch(() => ({ data: null })),
      ]);
      setFacilities(extractItems(fRes));
      setRows(extractItems(eRes));
      setRecommendations(extractItems(rRes));
      setReport(repRes.data || null);
      setMetrics(mRes?.data || null);
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [sampleMode, facilityId, loadSample]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const filtered = useMemo(() => {
    return rows.filter((r) => {
      if (facilityId && r.facilityId !== facilityId) return false;
      if (anomalyFilter === 'ANOMALY' && !r.anomalyDetected) return false;
      if (anomalyFilter === 'NORMAL' && r.anomalyDetected) return false;
      if (!matchesDateRange(r.recordedAt, startDate, endDate)) return false;
      return matchesSearch(r, search, ['zoneName', 'facilityName', 'assetTag', 'dataSource']);
    });
  }, [rows, facilityId, anomalyFilter, startDate, endDate, search]);

  const handleLogAndAnalyze = async (e) => {
    e.preventDefault();
    const targetFacId = form.facilityId || facilities[0]?.id;
    if (!targetFacId) return;
    const fac = facilities.find((f) => f.id === targetFacId);
    const payload = {
      facilityId: targetFacId,
      zoneName: form.zoneName,
      recordedAt: new Date().toISOString(),
      consumptionKwh: Number(form.consumptionKwh),
      peakDemandKw: Number(form.peakDemandKw),
      powerFactor: Number(form.powerFactor),
      waterM3: Number(form.waterM3),
      hvacKwh: Number(form.hvacKwh),
      dataSource: 'SYNTHETIC_IOT',
    };

    try {
      setAnalyzing(true);
      setStatusMsg('');
      if (sampleMode) {
        setRows((prev) => [{ id: `e-${Date.now()}`, facilityName: fac?.name || 'Facility', anomalyDetected: payload.consumptionKwh > 210, ...payload }, ...prev]);
        setStatusMsg('Sample Preview: Reading logged locally.');
      } else {
        const res = await operationsService.createEnergyUsage(payload);
        const alertsCount = res.data?.alertsTriggered || 0;
        const status = res.data?.analysis?.electricity_status || 'ANALYZED';
        setStatusMsg(`Energy Agent analyzed reading (${status}). Alerts triggered: ${alertsCount}.`);
        await loadData();
      }
      setShowForm(false);
    } catch (err) {
      setError(err.message);
    } finally {
      setAnalyzing(false);
    }
  };

  const handleRunForecast = async () => {
    const targetFacId = facilityId || facilities[0]?.id;
    if (!targetFacId) return;
    const latest = filtered[0];
    try {
      setAnalyzing(true);
      setError('');
      if (sampleMode) {
        setForecastResult({
          predicted_kwh: latest ? Math.round(latest.consumptionKwh * 0.96 * 10) / 10 : 165.0,
          predicted_water_m3: 11.8,
          model_algorithm: 'Sample Preview Forecast',
        });
      } else {
        const now = new Date();
        const res = await operationsService.predictEnergyDemand({
          facility_id: targetFacId,
          zone_name: latest?.zoneName || 'Central HVAC Plant',
          hour_of_day: now.getUTCHours(),
          day_of_week: (now.getUTCDay() + 6) % 7,
          month: now.getUTCMonth() + 1,
          is_weekend: now.getUTCDay() === 0 || now.getUTCDay() === 6,
          lag_1h_kwh: latest?.consumptionKwh || 150.0,
          lag_24h_kwh: latest?.consumptionKwh || 145.0,
          rolling_3h_mean_kwh: latest?.consumptionKwh || 148.0,
          expected_baseline_kwh: latest?.predictedKwh || latest?.consumptionKwh || 145.0,
          recent_water_m3: latest?.waterM3 || 10.0,
        });
        setForecastResult(res.data);
      }
    } catch (err) {
      setError(err.message);
    } finally {
      setAnalyzing(false);
    }
  };

  const dailyData = filtered.map((r) => ({
    label: `${String(r.recordedAt || '').slice(5, 10)} ${r.zoneName.split(' ')[0]}`,
    consumptionKwh: r.consumptionKwh,
    peakDemandKw: r.peakDemandKw,
  }));

  const columns = [
    { key: 'recordedAt', label: 'Timestamp', render: (r) => <span className="font-mono text-xs">{String(r.recordedAt).slice(0, 16).replace('T', ' ')}</span> },
    { key: 'facilityName', label: 'Facility' },
    { key: 'zoneName', label: 'Zone' },
    { key: 'consumptionKwh', label: 'Electricity (kWh)', render: (r) => <span className="font-mono text-cyan-300">{r.consumptionKwh}</span> },
    { key: 'predictedKwh', label: 'ML Forecast (kWh)', render: (r) => <span className="font-mono text-violet-300">{r.predictedKwh ?? '--'}</span> },
    { key: 'waterM3', label: 'Water (m³)', render: (r) => <span className="font-mono text-sky-300">{r.waterM3 ?? 0}</span> },
    { key: 'hvacKwh', label: 'HVAC (kWh)', render: (r) => <span className="font-mono text-amber-300">{r.hvacKwh ?? '--'}</span> },
    { key: 'anomalyDetected', label: 'Anomaly', render: (r) => <SeverityBadge severity={r.anomalyDetected ? 'HIGH' : 'LOW'} /> },
    { key: 'dataSource', label: 'Source', render: (r) => <DataOriginBadge source={r.dataSource} /> },
  ];

  const anomalyTest = metrics?.anomaly_detection?.test;
  const forecastTest = metrics?.forecasting?.test;

  return (
    <div>
      <PageHeader
        title="Energy Agent — Monitoring & Analytics"
        subtitle="Electricity, water & HVAC sub-metering with Scikit-learn IsolationForest anomaly detection and forecasting"
        action={
          <div className="flex flex-wrap gap-2">
            <button
              type="button"
              onClick={handleRunForecast}
              disabled={analyzing}
              className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-lg bg-violet-500/20 hover:bg-violet-500/30 text-violet-200 text-xs font-semibold border border-violet-500/30"
            >
              <Sparkles className="w-3.5 h-3.5" />
              Forecast Next Hour
            </button>
            {hasRole('ADMIN', 'FACILITY_MANAGER') && (
              <button
                type="button"
                onClick={() => setShowForm((v) => !v)}
                className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg bg-cyan-500 hover:bg-cyan-400 text-slate-950 text-xs font-semibold"
              >
                <Plus className="w-4 h-4" />
                Ingest &amp; Analyze Reading
              </button>
            )}
          </div>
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

      {forecastResult && (
        <div className="mb-5 p-4 rounded-xl bg-violet-500/10 border border-violet-500/30 flex flex-wrap items-center justify-between gap-4 text-xs">
          <div>
            <span className="font-semibold text-violet-200">Next-Hour ML Demand Forecast:</span>{' '}
            <span className="font-mono text-white">{forecastResult.predicted_kwh} kWh</span> electricity |{' '}
            <span className="font-mono text-sky-300">{forecastResult.predicted_water_m3} m³</span> water
          </div>
          <span className="text-slate-400 font-mono">{forecastResult.model_algorithm}</span>
        </div>
      )}

      {showForm && (
        <form onSubmit={handleLogAndAnalyze} className="bg-slate-900 border border-cyan-500/30 rounded-xl p-5 mb-6 grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
          <div>
            <label className="block text-xs text-slate-400 mb-1">Facility</label>
            <select value={form.facilityId || facilities[0]?.id || ''} onChange={(e) => setForm({ ...form, facilityId: e.target.value })} className="w-full px-3 py-2 rounded-lg bg-slate-950 border border-slate-800 text-sm text-slate-100">
              {facilities.map((f) => <option key={f.id} value={f.id}>{f.name}</option>)}
            </select>
          </div>
          <div>
            <label className="block text-xs text-slate-400 mb-1">Zone</label>
            <input value={form.zoneName} onChange={(e) => setForm({ ...form, zoneName: e.target.value })} className="w-full px-3 py-2 rounded-lg bg-slate-950 border border-slate-800 text-sm text-slate-100" required />
          </div>
          <div>
            <label className="block text-xs text-slate-400 mb-1">Electricity (kWh)</label>
            <input type="number" step="0.1" value={form.consumptionKwh} onChange={(e) => setForm({ ...form, consumptionKwh: e.target.value })} className="w-full px-3 py-2 rounded-lg bg-slate-950 border border-slate-800 text-sm text-slate-100" required />
          </div>
          <div>
            <label className="block text-xs text-slate-400 mb-1">HVAC Load (kWh)</label>
            <input type="number" step="0.1" value={form.hvacKwh} onChange={(e) => setForm({ ...form, hvacKwh: e.target.value })} className="w-full px-3 py-2 rounded-lg bg-slate-950 border border-slate-800 text-sm text-slate-100" />
          </div>
          <div>
            <label className="block text-xs text-slate-400 mb-1">Water (m³)</label>
            <input type="number" step="0.1" value={form.waterM3} onChange={(e) => setForm({ ...form, waterM3: e.target.value })} className="w-full px-3 py-2 rounded-lg bg-slate-950 border border-slate-800 text-sm text-slate-100" required />
          </div>
          <div>
            <label className="block text-xs text-slate-400 mb-1">Peak Demand (kW)</label>
            <input type="number" step="0.1" value={form.peakDemandKw} onChange={(e) => setForm({ ...form, peakDemandKw: e.target.value })} className="w-full px-3 py-2 rounded-lg bg-slate-950 border border-slate-800 text-sm text-slate-100" required />
          </div>
          <div>
            <label className="block text-xs text-slate-400 mb-1">Power Factor (0-1)</label>
            <input type="number" step="0.01" min="0" max="1" value={form.powerFactor} onChange={(e) => setForm({ ...form, powerFactor: e.target.value })} className="w-full px-3 py-2 rounded-lg bg-slate-950 border border-slate-800 text-sm text-slate-100" required />
          </div>
          <div className="flex items-end gap-2">
            <button type="submit" disabled={analyzing} className="px-4 py-2 rounded-lg bg-cyan-500 text-slate-950 text-xs font-semibold">Analyze &amp; Save</button>
            <button type="button" onClick={() => setShowForm(false)} className="px-4 py-2 rounded-lg bg-slate-800 text-slate-300 text-xs">Cancel</button>
          </div>
        </form>
      )}

      {/* Energy & Water KPIs */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4 mb-6">
        <KpiCard title="Total Electricity" value={report ? `${report.totalElectricityKwh} kWh` : '--'} icon={Zap} accent="text-amber-400" />
        <KpiCard title="Total Water Usage" value={report ? `${report.totalWaterM3} m³` : '--'} subtitle="Utility / simulated meter" icon={Droplets} accent="text-sky-400" />
        <KpiCard title="HVAC Load Share" value={report ? `${report.hvacSharePct}%` : '--'} icon={Gauge} accent="text-cyan-400" />
        <KpiCard title="Energy Anomalies" value={report ? report.anomaliesDetected : '--'} subtitle="Flagged by IsolationForest / rules" icon={Activity} accent="text-red-400" />
      </div>

      {/* Actual ML Model Metrics (Pulled Live from /api/v1/energy/metrics) */}
      {metrics && (
        <div className="bg-slate-900 border border-slate-800 rounded-xl p-4 mb-6 grid grid-cols-1 md:grid-cols-2 gap-4 text-xs">
          <div>
            <div className="font-semibold text-cyan-300 mb-1">IsolationForest Anomaly Evaluation (Held-out Test Split)</div>
            <div className="text-slate-300 font-mono">
              Accuracy: {anomalyTest ? `${(anomalyTest.accuracy * 100).toFixed(2)}%` : '--'} | Precision: {anomalyTest?.precision ?? '--'} | Recall: {anomalyTest?.recall ?? '--'} | F1: {anomalyTest?.f1 ?? '--'}
            </div>
          </div>
          <div>
            <div className="font-semibold text-violet-300 mb-1">Demand Forecasting Evaluation (UCI ID 235 Test Split)</div>
            <div className="text-slate-300 font-mono">
              MAE: {forecastTest?.model_mae_kwh ?? '--'} kWh | RMSE: {forecastTest?.model_rmse_kwh ?? '--'} kWh | R²: {forecastTest?.model_r2 ?? '--'}
            </div>
          </div>
        </div>
      )}

      <FilterBar
        searchValue={search}
        onSearchChange={(v) => { setSearch(v); setPage(0); }}
        searchPlaceholder="Search zone, asset, or source..."
        facilities={facilities}
        selectedFacility={facilityId}
        onFacilityChange={(v) => { setFacilityId(v); setPage(0); }}
        statusOptions={['ANOMALY', 'NORMAL']}
        selectedStatus={anomalyFilter}
        onStatusChange={(v) => { setAnomalyFilter(v); setPage(0); }}
        statusLabel="All Readings"
        startDate={startDate}
        endDate={endDate}
        onStartDateChange={setStartDate}
        onEndDateChange={setEndDate}
        onReset={() => { setSearch(''); setFacilityId(''); setAnomalyFilter(''); setStartDate(''); setEndDate(''); setPage(0); }}
      />

      {loading ? (
        <LoadingSpinner />
      ) : (
        <>
          <div className="grid grid-cols-1 lg:grid-cols-2 gap-6 mb-6">
            <ChartCard title="Daily Energy Usage" subtitle="Observed kWh & Peak Demand (kW)">
              <DailyEnergyChart data={dailyData} />
            </ChartCard>
            <ChartCard title="Monthly Energy Trends" subtitle="Consumption vs efficiency baseline">
              <MonthlyEnergyTrendChart data={sampleMode ? SAMPLE_MONTHLY_ENERGY : dailyData.map((d) => ({ month: d.label, actualKwh: d.consumptionKwh, targetKwh: d.peakDemandKw }))} />
            </ChartCard>
          </div>

          <div className="mb-6">
            <DataTable columns={columns} rows={filtered} page={page} pageSize={5} onPageChange={setPage} />
          </div>

          <div className="bg-slate-900 border border-slate-800 rounded-xl p-5">
            <h3 className="text-sm font-semibold text-slate-100 mb-3">Energy Agent Recommendations</h3>
            <div className="space-y-2.5">
              {recommendations.map((rec) => (
                <div key={rec.id} className="p-3.5 rounded-lg bg-slate-950 border border-slate-800 flex items-center justify-between gap-4">
                  <div>
                    <div className="flex items-center gap-2 mb-1">
                      <SeverityBadge severity={rec.priority} />
                      <StatusBadge status={rec.status} />
                      <span className="text-xs font-mono text-emerald-300">Est. ${Number(rec.estimatedSavingsUsd || 0).toFixed(2)}</span>
                    </div>
                    <div className="text-sm font-medium text-white">{rec.title}</div>
                    <div className="text-xs text-slate-400">{rec.recommendationText}</div>
                  </div>
                </div>
              ))}
              {recommendations.length === 0 && <div className="text-xs text-slate-500">No Energy Agent recommendations recorded yet.</div>}
            </div>
          </div>
        </>
      )}
    </div>
  );
}
