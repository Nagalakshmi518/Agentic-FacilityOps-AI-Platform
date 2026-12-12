import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { Users } from 'lucide-react';
import { facilityService } from '../api/facilityService';
import { operationsService } from '../api/operationsService';
import { SAMPLE_FACILITIES, SAMPLE_OCCUPANCY } from '../api/sampleData';
import { ChartCard, OccupancyTrendChart } from '../components/charts/FacilityCharts';
import { DataOriginBadge } from '../components/common/Badges';
import DataTable from '../components/common/DataTable';
import FilterBar from '../components/common/FilterBar';
import { ErrorBanner, LoadingSpinner, PageHeader, SampleDataBanner } from '../components/common/StateFeedback';
import { useAuth } from '../context/AuthContext';
import { extractItems, matchesDateRange, matchesSearch } from '../hooks/dataUtils';

export default function OccupancyPage() {
  const { sampleMode, setSampleMode } = useAuth();
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [facilities, setFacilities] = useState([]);
  const [records, setRecords] = useState([]);

  const [search, setSearch] = useState('');
  const [facilityId, setFacilityId] = useState('');
  const [startDate, setStartDate] = useState('');
  const [endDate, setEndDate] = useState('');
  const [page, setPage] = useState(0);

  const loadSample = useCallback(() => {
    setSampleMode(true);
    setFacilities(SAMPLE_FACILITIES);
    setRecords(SAMPLE_OCCUPANCY);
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
      const [fRes, oRes] = await Promise.all([
        facilityService.listFacilities({ page: 0, size: 100 }),
        operationsService.listOccupancyRecords({ page: 0, size: 200 }),
      ]);
      setFacilities(extractItems(fRes));
      setRecords(extractItems(oRes));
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
    return records.filter((r) => {
      if (facilityId && r.facilityId !== facilityId) return false;
      if (!matchesDateRange(r.recordedAt, startDate, endDate)) return false;
      return matchesSearch(r, search, ['zoneName', 'facilityName', 'dataSource']);
    });
  }, [records, facilityId, startDate, endDate, search]);

  const trendData = filtered.map((r) => ({
    label: `${String(r.recordedAt || '').slice(5, 10)} ${r.zoneName.split(' ')[0]}`,
    utilizationPct: r.utilizationPct,
  }));

  const columns = [
    { key: 'recordedAt', label: 'Timestamp', render: (r) => <span className="font-mono text-xs">{String(r.recordedAt).slice(0, 16).replace('T', ' ')}</span> },
    { key: 'facilityName', label: 'Facility' },
    { key: 'zoneName', label: 'Zone' },
    { key: 'occupiedCount', label: 'Occupied / Cap', render: (r) => `${r.occupiedCount} / ${r.capacity}` },
    { key: 'utilizationPct', label: 'Utilization', render: (r) => <span className="font-mono text-emerald-300">{r.utilizationPct}%</span> },
    { key: 'co2Ppm', label: 'CO2 (ppm)' },
    { key: 'temperatureC', label: 'Temp (°C)' },
    { key: 'dataSource', label: 'Source', render: (r) => <DataOriginBadge source={r.dataSource} /> },
  ];

  return (
    <div>
      <PageHeader
        title="Occupancy Analytics Dashboard"
        subtitle="Zone capacity utilization, badge-proxy counts, CO2 air quality & thermal comfort"
      />

      <SampleDataBanner visible={sampleMode} />
      <ErrorBanner message={error} onRetry={loadData} onEnableSample={loadSample} />

      <FilterBar
        searchValue={search}
        onSearchChange={(v) => { setSearch(v); setPage(0); }}
        searchPlaceholder="Search zone or facility..."
        facilities={facilities}
        selectedFacility={facilityId}
        onFacilityChange={(v) => { setFacilityId(v); setPage(0); }}
        startDate={startDate}
        endDate={endDate}
        onStartDateChange={setStartDate}
        onEndDateChange={setEndDate}
        onReset={() => { setSearch(''); setFacilityId(''); setStartDate(''); setEndDate(''); setPage(0); }}
      />

      {loading ? (
        <LoadingSpinner />
      ) : (
        <>
          <div className="mb-6">
            <ChartCard title="Occupancy Trends" subtitle="Zone utilization percentage across sampled intervals" badge={<Users className="w-4 h-4 text-emerald-400" />}>
              <OccupancyTrendChart data={trendData} />
            </ChartCard>
          </div>
          <DataTable columns={columns} rows={filtered} page={page} pageSize={5} onPageChange={setPage} />
        </>
      )}
    </div>
  );
}
