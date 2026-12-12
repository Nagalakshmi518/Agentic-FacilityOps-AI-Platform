import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { BellRing, Check, CheckCheck } from 'lucide-react';
import { facilityService } from '../api/facilityService';
import { governanceService } from '../api/governanceService';
import { SAMPLE_ALERTS, SAMPLE_FACILITIES } from '../api/sampleData';
import { SeverityBadge, StatusBadge } from '../components/common/Badges';
import DataTable from '../components/common/DataTable';
import FilterBar from '../components/common/FilterBar';
import { ErrorBanner, LoadingSpinner, PageHeader, SampleDataBanner } from '../components/common/StateFeedback';
import { useAuth } from '../context/AuthContext';
import { extractItems, matchesDateRange, matchesSearch } from '../hooks/dataUtils';

export default function AlertsPage() {
  const { sampleMode, setSampleMode, hasRole } = useAuth();
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [facilities, setFacilities] = useState([]);
  const [alerts, setAlerts] = useState([]);

  const [search, setSearch] = useState('');
  const [facilityId, setFacilityId] = useState('');
  const [statusFilter, setStatusFilter] = useState('');
  const [startDate, setStartDate] = useState('');
  const [endDate, setEndDate] = useState('');
  const [page, setPage] = useState(0);

  const loadSample = useCallback(() => {
    setSampleMode(true);
    setFacilities(SAMPLE_FACILITIES);
    setAlerts(SAMPLE_ALERTS);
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
      const [fRes, aRes] = await Promise.all([
        facilityService.listFacilities({ page: 0, size: 100 }),
        governanceService.listAlerts({ page: 0, size: 200 }),
      ]);
      setFacilities(extractItems(fRes));
      setAlerts(extractItems(aRes));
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
    return alerts.filter((a) => {
      if (facilityId && a.facilityId !== facilityId) return false;
      if (statusFilter && a.status !== statusFilter) return false;
      if (!matchesDateRange(a.triggeredAt, startDate, endDate)) return false;
      return matchesSearch(a, search, ['title', 'message', 'sourceAgent', 'facilityName']);
    });
  }, [alerts, facilityId, statusFilter, startDate, endDate, search]);

  const handleAction = async (id, action) => {
    try {
      if (sampleMode) {
        setAlerts((prev) =>
          prev.map((a) => (a.id === id ? { ...a, status: action === 'ack' ? 'ACKNOWLEDGED' : 'RESOLVED' } : a))
        );
      } else {
        if (action === 'ack') await governanceService.acknowledgeAlert(id);
        else await governanceService.resolveAlert(id);
        await loadData();
      }
    } catch (err) {
      setError(err.message);
    }
  };

  const columns = [
    { key: 'triggeredAt', label: 'Triggered', render: (r) => <span className="font-mono text-xs">{String(r.triggeredAt).slice(0, 16).replace('T', ' ')}</span> },
    { key: 'sourceAgent', label: 'Source', render: (r) => <span className="font-mono text-xs text-cyan-400">{r.sourceAgent}</span> },
    { key: 'facilityName', label: 'Facility' },
    { key: 'title', label: 'Alert', render: (r) => <div><div className="font-medium text-white">{r.title}</div><div className="text-xs text-slate-400">{r.message}</div></div> },
    { key: 'severity', label: 'Severity', render: (r) => <SeverityBadge severity={r.severity} /> },
    { key: 'status', label: 'Status', render: (r) => <StatusBadge status={r.status} /> },
    {
      key: 'actions',
      label: 'Actions',
      render: (r) =>
        hasRole('ADMIN', 'FACILITY_MANAGER') && r.status !== 'RESOLVED' ? (
          <div className="flex gap-2">
            {r.status === 'OPEN' && (
              <button type="button" onClick={() => handleAction(r.id, 'ack')} className="inline-flex items-center gap-1 px-2.5 py-1 rounded bg-sky-500/20 text-sky-300 text-xs border border-sky-500/30">
                <Check className="w-3 h-3" /> Ack
              </button>
            )}
            <button type="button" onClick={() => handleAction(r.id, 'resolve')} className="inline-flex items-center gap-1 px-2.5 py-1 rounded bg-emerald-500/20 text-emerald-300 text-xs border border-emerald-500/30">
              <CheckCheck className="w-3 h-3" /> Resolve
            </button>
          </div>
        ) : (
          <span className="text-xs text-slate-500">—</span>
        ),
    },
  ];

  return (
    <div>
      <PageHeader
        title="Alerts & Notifications"
        subtitle="Real-time facility incident queue, escalation workflow, and resolution tracking"
        action={<div className="inline-flex items-center gap-2 px-3 py-1.5 rounded-lg bg-slate-900 border border-slate-800 text-xs text-slate-300"><BellRing className="w-4 h-4 text-amber-400" /> {alerts.filter((a) => a.status === 'OPEN').length} Open Alerts</div>}
      />

      <SampleDataBanner visible={sampleMode} />
      <ErrorBanner message={error} onRetry={loadData} onEnableSample={loadSample} />

      <FilterBar
        searchValue={search}
        onSearchChange={(v) => { setSearch(v); setPage(0); }}
        searchPlaceholder="Search alert title, message, or agent..."
        facilities={facilities}
        selectedFacility={facilityId}
        onFacilityChange={(v) => { setFacilityId(v); setPage(0); }}
        statusOptions={['OPEN', 'ACKNOWLEDGED', 'RESOLVED']}
        selectedStatus={statusFilter}
        onStatusChange={(v) => { setStatusFilter(v); setPage(0); }}
        statusLabel="All Alert Statuses"
        startDate={startDate}
        endDate={endDate}
        onStartDateChange={setStartDate}
        onEndDateChange={setEndDate}
        onReset={() => { setSearch(''); setFacilityId(''); setStatusFilter(''); setStartDate(''); setEndDate(''); setPage(0); }}
      />

      {loading ? <LoadingSpinner /> : <DataTable columns={columns} rows={filtered} page={page} pageSize={6} onPageChange={setPage} />}
    </div>
  );
}
