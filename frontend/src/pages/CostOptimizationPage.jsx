import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { CheckCircle2, DollarSign, XCircle } from 'lucide-react';
import { facilityService } from '../api/facilityService';
import { governanceService } from '../api/governanceService';
import { operationsService } from '../api/operationsService';
import { SAMPLE_COST_REPORTS, SAMPLE_FACILITIES, SAMPLE_RECOMMENDATIONS } from '../api/sampleData';
import { ChartCard, CostDistributionChart } from '../components/charts/FacilityCharts';
import { DataOriginBadge, SeverityBadge, StatusBadge } from '../components/common/Badges';
import DataTable from '../components/common/DataTable';
import FilterBar from '../components/common/FilterBar';
import { ErrorBanner, LoadingSpinner, PageHeader, SampleDataBanner } from '../components/common/StateFeedback';
import { useAuth } from '../context/AuthContext';
import { extractItems, matchesDateRange, matchesSearch } from '../hooks/dataUtils';

export default function CostOptimizationPage() {
  const { sampleMode, setSampleMode, hasRole } = useAuth();
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [facilities, setFacilities] = useState([]);
  const [reports, setReports] = useState([]);
  const [recommendations, setRecommendations] = useState([]);

  const [search, setSearch] = useState('');
  const [facilityId, setFacilityId] = useState('');
  const [tariffFilter, setTariffFilter] = useState('');
  const [startDate, setStartDate] = useState('');
  const [endDate, setEndDate] = useState('');
  const [page, setPage] = useState(0);

  const loadSample = useCallback(() => {
    setSampleMode(true);
    setFacilities(SAMPLE_FACILITIES);
    setReports(SAMPLE_COST_REPORTS);
    setRecommendations(SAMPLE_RECOMMENDATIONS);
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
      const [fRes, cRes, rRes] = await Promise.all([
        facilityService.listFacilities({ page: 0, size: 100 }),
        operationsService.listCostReports({ page: 0, size: 200 }),
        governanceService.listRecommendations({ page: 0, size: 50 }),
      ]);
      setFacilities(extractItems(fRes));
      setReports(extractItems(cRes));
      setRecommendations(extractItems(rRes));
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [sampleMode, loadSample]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const filtered = useMemo(() => {
    return reports.filter((r) => {
      if (facilityId && r.facilityId !== facilityId) return false;
      if (tariffFilter && r.tariffTier !== tariffFilter) return false;
      if (!matchesDateRange(r.reportPeriodStart, startDate, endDate)) return false;
      return matchesSearch(r, search, ['facilityName', 'tariffTier', 'periodType']);
    });
  }, [reports, facilityId, tariffFilter, startDate, endDate, search]);

  const costDistData = useMemo(() => {
    const sums = { Electricity: 0, Water: 0, Maintenance: 0, Operational: 0 };
    filtered.forEach((c) => {
      sums.Electricity += Number(c.electricityCostUsd) || 0;
      sums.Water += Number(c.waterCostUsd) || 0;
      sums.Maintenance += Number(c.maintenanceCostUsd) || 0;
      sums.Operational += Number(c.operationalCostUsd) || 0;
    });
    return Object.entries(sums)
      .map(([category, amount]) => ({ category, amount: Math.round(amount * 100) / 100 }))
      .filter((x) => x.amount > 0);
  }, [filtered]);

  const handleDecision = async (id, status) => {
    try {
      if (sampleMode) {
        setRecommendations((prev) => prev.map((r) => (r.id === id ? { ...r, status } : r)));
      } else {
        await governanceService.updateRecommendationStatus(id, status);
        await loadData();
      }
    } catch (err) {
      setError(err.message);
    }
  };

  const columns = [
    { key: 'reportPeriodStart', label: 'Period', render: (r) => <span className="font-mono text-xs">{r.reportPeriodStart}</span> },
    { key: 'facilityName', label: 'Facility' },
    { key: 'tariffTier', label: 'Tariff Tier' },
    { key: 'electricityCostUsd', label: 'Electricity ($)', render: (r) => `$${Number(r.electricityCostUsd).toFixed(2)}` },
    { key: 'waterCostUsd', label: 'Water ($)', render: (r) => `$${Number(r.waterCostUsd).toFixed(2)}` },
    { key: 'maintenanceCostUsd', label: 'Maint. ($)', render: (r) => `$${Number(r.maintenanceCostUsd).toFixed(2)}` },
    { key: 'totalCostUsd', label: 'Total OPEX ($)', render: (r) => <span className="font-semibold text-white">${Number(r.totalCostUsd).toFixed(2)}</span> },
    { key: 'projectedSavingsUsd', label: 'Savings ($)', render: (r) => <span className="font-mono text-emerald-300">${Number(r.projectedSavingsUsd).toFixed(2)}</span> },
    { key: 'dataSource', label: 'Source', render: (r) => <DataOriginBadge source={r.dataSource} /> },
  ];

  return (
    <div>
      <PageHeader
        title="Cost Optimization Dashboard"
        subtitle="Operational expenditure breakdown across utilities, maintenance, and optimization actions"
      />

      <SampleDataBanner visible={sampleMode} />
      <ErrorBanner message={error} onRetry={loadData} onEnableSample={loadSample} />

      <FilterBar
        searchValue={search}
        onSearchChange={(v) => { setSearch(v); setPage(0); }}
        searchPlaceholder="Search facility or tariff..."
        facilities={facilities}
        selectedFacility={facilityId}
        onFacilityChange={(v) => { setFacilityId(v); setPage(0); }}
        statusOptions={['OFF_PEAK', 'MID_PEAK', 'ON_PEAK', 'BLENDED']}
        selectedStatus={tariffFilter}
        onStatusChange={(v) => { setTariffFilter(v); setPage(0); }}
        statusLabel="All Tariff Tiers"
        startDate={startDate}
        endDate={endDate}
        onStartDateChange={setStartDate}
        onEndDateChange={setEndDate}
        onReset={() => { setSearch(''); setFacilityId(''); setTariffFilter(''); setStartDate(''); setEndDate(''); setPage(0); }}
      />

      {loading ? (
        <LoadingSpinner />
      ) : (
        <>
          <div className="grid grid-cols-1 lg:grid-cols-3 gap-6 mb-6">
            <ChartCard title="Operational Cost Distribution" subtitle="Electricity, water, maintenance & ops" badge={<DollarSign className="w-4 h-4 text-emerald-400" />}>
              <CostDistributionChart data={costDistData} />
            </ChartCard>

            <div className="lg:col-span-2 bg-slate-900 border border-slate-800 rounded-xl p-5">
              <h3 className="text-sm font-semibold text-slate-100 mb-3">Cost &amp; Efficiency Recommendations</h3>
              <div className="space-y-3 max-h-64 overflow-y-auto pr-1">
                {recommendations.map((rec) => (
                  <div key={rec.id} className="p-3.5 rounded-lg bg-slate-950 border border-slate-800 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                    <div>
                      <div className="flex items-center gap-2 mb-1">
                        <span className="text-xs font-mono text-cyan-400">{rec.agentName}</span>
                        <SeverityBadge severity={rec.priority} />
                        <StatusBadge status={rec.status} />
                        <span className="text-xs font-mono text-emerald-300">Est. ${Number(rec.estimatedSavingsUsd).toFixed(2)}</span>
                      </div>
                      <div className="text-sm font-medium text-slate-100">{rec.title}</div>
                      <div className="text-xs text-slate-400 mt-0.5">{rec.recommendationText}</div>
                    </div>
                    {hasRole('ADMIN', 'FACILITY_MANAGER') && rec.status === 'PENDING' && (
                      <div className="flex gap-2 shrink-0">
                        <button type="button" onClick={() => handleDecision(rec.id, 'ACCEPTED')} className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded bg-emerald-500/20 text-emerald-300 text-xs border border-emerald-500/30">
                          <CheckCircle2 className="w-3.5 h-3.5" /> Accept
                        </button>
                        <button type="button" onClick={() => handleDecision(rec.id, 'DISMISSED')} className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded bg-slate-800 text-slate-300 text-xs border border-slate-700">
                          <XCircle className="w-3.5 h-3.5" /> Dismiss
                        </button>
                      </div>
                    )}
                  </div>
                ))}
              </div>
            </div>
          </div>

          <DataTable columns={columns} rows={filtered} page={page} pageSize={5} onPageChange={setPage} />
        </>
      )}
    </div>
  );
}
