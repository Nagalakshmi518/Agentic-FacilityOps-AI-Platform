import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { Plus, ShieldAlert } from 'lucide-react';
import { facilityService } from '../api/facilityService';
import { operationsService } from '../api/operationsService';
import { SAMPLE_FACILITIES, SAMPLE_SECURITY } from '../api/sampleData';
import { ChartCard, SecurityDistributionChart } from '../components/charts/FacilityCharts';
import { DataOriginBadge, SeverityBadge } from '../components/common/Badges';
import DataTable from '../components/common/DataTable';
import FilterBar from '../components/common/FilterBar';
import { ErrorBanner, LoadingSpinner, PageHeader, SampleDataBanner } from '../components/common/StateFeedback';
import { useAuth } from '../context/AuthContext';
import { extractItems, matchesDateRange, matchesSearch } from '../hooks/dataUtils';

export default function SecurityPage() {
  const { sampleMode, setSampleMode, hasRole } = useAuth();
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [facilities, setFacilities] = useState([]);
  const [events, setEvents] = useState([]);

  const [search, setSearch] = useState('');
  const [facilityId, setFacilityId] = useState('');
  const [severityFilter, setSeverityFilter] = useState('');
  const [startDate, setStartDate] = useState('');
  const [endDate, setEndDate] = useState('');
  const [page, setPage] = useState(0);

  const [showForm, setShowForm] = useState(false);
  const [form, setForm] = useState({ facilityId: '', zoneName: 'Server Hall A', badgeId: 'UNKNOWN', eventType: 'DOOR_HELD_OPEN', severity: 'HIGH', doorHeldSeconds: '28', description: 'Prolonged door open sensor event.' });

  const loadSample = useCallback(() => {
    setSampleMode(true);
    setFacilities(SAMPLE_FACILITIES);
    setEvents(SAMPLE_SECURITY);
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
      const [fRes, sRes] = await Promise.all([
        facilityService.listFacilities({ page: 0, size: 100 }),
        operationsService.listSecurityEvents({ page: 0, size: 200 }),
      ]);
      setFacilities(extractItems(fRes));
      setEvents(extractItems(sRes));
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
    return events.filter((ev) => {
      if (facilityId && ev.facilityId !== facilityId) return false;
      if (severityFilter && ev.severity !== severityFilter) return false;
      if (!matchesDateRange(ev.eventTime, startDate, endDate)) return false;
      return matchesSearch(ev, search, ['zoneName', 'badgeId', 'eventType', 'description', 'facilityName']);
    });
  }, [events, facilityId, severityFilter, startDate, endDate, search]);

  const distData = useMemo(() => {
    const counts = {};
    filtered.forEach((e) => {
      counts[e.eventType] = (counts[e.eventType] || 0) + 1;
    });
    return Object.entries(counts).map(([eventType, count]) => ({ eventType, count }));
  }, [filtered]);

  const handleReportEvent = async (e) => {
    e.preventDefault();
    const targetFacId = form.facilityId || facilities[0]?.id;
    if (!targetFacId) return;
    const fac = facilities.find((f) => f.id === targetFacId);
    const payload = {
      facilityId: targetFacId,
      zoneName: form.zoneName,
      eventTime: new Date().toISOString(),
      badgeId: form.badgeId,
      eventType: form.eventType,
      afterHours: true,
      doorHeldSeconds: Number(form.doorHeldSeconds),
      severity: form.severity,
      description: form.description,
      dataSource: 'SYNTHETIC_IOT',
    };
    try {
      if (sampleMode) {
        setEvents((prev) => [{ id: `s-${Date.now()}`, facilityName: fac?.name || 'Facility', anomalyScore: 0.78, ...payload }, ...prev]);
      } else {
        await operationsService.createSecurityEvent(payload);
        await loadData();
      }
      setShowForm(false);
    } catch (err) {
      setError(err.message);
    }
  };

  const columns = [
    { key: 'eventTime', label: 'Event Time', render: (r) => <span className="font-mono text-xs">{String(r.eventTime).slice(0, 16).replace('T', ' ')}</span> },
    { key: 'facilityName', label: 'Facility' },
    { key: 'zoneName', label: 'Zone' },
    { key: 'badgeId', label: 'Badge ID', render: (r) => <span className="font-mono text-xs">{r.badgeId || 'UNKNOWN'}</span> },
    { key: 'eventType', label: 'Event Type' },
    { key: 'doorHeldSeconds', label: 'Door Held (s)' },
    { key: 'severity', label: 'Severity', render: (r) => <SeverityBadge severity={r.severity} /> },
    { key: 'dataSource', label: 'Source', render: (r) => <DataOriginBadge source={r.dataSource} /> },
  ];

  return (
    <div>
      <PageHeader
        title="Security Monitoring Dashboard"
        subtitle="Access-control logs, after-hours entry audit, and door anomaly tracking"
        action={
          hasRole('ADMIN', 'FACILITY_MANAGER') && (
            <button
              type="button"
              onClick={() => setShowForm((v) => !v)}
              className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg bg-cyan-500 hover:bg-cyan-400 text-slate-950 text-xs font-semibold"
            >
              <Plus className="w-4 h-4" />
              Report Security Event
            </button>
          )
        }
      />

      <SampleDataBanner visible={sampleMode} />
      <ErrorBanner message={error} onRetry={loadData} onEnableSample={loadSample} />

      {showForm && (
        <form onSubmit={handleReportEvent} className="bg-slate-900 border border-cyan-500/30 rounded-xl p-5 mb-6 grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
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
            <label className="block text-xs text-slate-400 mb-1">Event Type</label>
            <select value={form.eventType} onChange={(e) => setForm({ ...form, eventType: e.target.value })} className="w-full px-3 py-2 rounded-lg bg-slate-950 border border-slate-800 text-sm text-slate-100">
              <option value="ENTRY_GRANTED">ENTRY_GRANTED</option>
              <option value="ENTRY_DENIED">ENTRY_DENIED</option>
              <option value="DOOR_HELD_OPEN">DOOR_HELD_OPEN</option>
              <option value="DOOR_FORCED">DOOR_FORCED</option>
              <option value="AFTER_HOURS_ACCESS">AFTER_HOURS_ACCESS</option>
            </select>
          </div>
          <div>
            <label className="block text-xs text-slate-400 mb-1">Severity</label>
            <select value={form.severity} onChange={(e) => setForm({ ...form, severity: e.target.value })} className="w-full px-3 py-2 rounded-lg bg-slate-950 border border-slate-800 text-sm text-slate-100">
              <option value="LOW">LOW</option>
              <option value="MEDIUM">MEDIUM</option>
              <option value="HIGH">HIGH</option>
              <option value="CRITICAL">CRITICAL</option>
            </select>
          </div>
          <div>
            <label className="block text-xs text-slate-400 mb-1">Badge ID</label>
            <input value={form.badgeId} onChange={(e) => setForm({ ...form, badgeId: e.target.value })} className="w-full px-3 py-2 rounded-lg bg-slate-950 border border-slate-800 text-sm text-slate-100" />
          </div>
          <div className="flex items-end gap-2">
            <button type="submit" className="px-4 py-2 rounded-lg bg-cyan-500 text-slate-950 text-xs font-semibold">Save Event</button>
            <button type="button" onClick={() => setShowForm(false)} className="px-4 py-2 rounded-lg bg-slate-800 text-slate-300 text-xs">Cancel</button>
          </div>
        </form>
      )}

      <FilterBar
        searchValue={search}
        onSearchChange={(v) => { setSearch(v); setPage(0); }}
        searchPlaceholder="Search badge ID, zone, or description..."
        facilities={facilities}
        selectedFacility={facilityId}
        onFacilityChange={(v) => { setFacilityId(v); setPage(0); }}
        statusOptions={['LOW', 'MEDIUM', 'HIGH', 'CRITICAL']}
        selectedStatus={severityFilter}
        onStatusChange={(v) => { setSeverityFilter(v); setPage(0); }}
        statusLabel="All Severities"
        startDate={startDate}
        endDate={endDate}
        onStartDateChange={setStartDate}
        onEndDateChange={setEndDate}
        onReset={() => { setSearch(''); setFacilityId(''); setSeverityFilter(''); setStartDate(''); setEndDate(''); setPage(0); }}
      />

      {loading ? (
        <LoadingSpinner />
      ) : (
        <>
          <div className="mb-6">
            <ChartCard title="Security Event Distribution" subtitle="Count by access-control event type" badge={<ShieldAlert className="w-4 h-4 text-red-400" />}>
              <SecurityDistributionChart data={distData} />
            </ChartCard>
          </div>
          <DataTable columns={columns} rows={filtered} page={page} pageSize={5} onPageChange={setPage} />
        </>
      )}
    </div>
  );
}
