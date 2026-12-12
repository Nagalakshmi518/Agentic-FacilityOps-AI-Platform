import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { Download, FileBarChart, FileText } from 'lucide-react';
import { facilityService } from '../api/facilityService';
import { governanceService } from '../api/governanceService';
import { operationsService } from '../api/operationsService';
import {
  SAMPLE_AGENT_LOGS,
  SAMPLE_ALERTS,
  SAMPLE_COST_REPORTS,
  SAMPLE_ENERGY,
  SAMPLE_FACILITIES,
  SAMPLE_MAINTENANCE,
  SAMPLE_OCCUPANCY,
  SAMPLE_RECOMMENDATIONS,
  SAMPLE_SECURITY,
} from '../api/sampleData';
import { ChartCard, CostDistributionChart, DailyEnergyChart } from '../components/charts/FacilityCharts';
import DataTable from '../components/common/DataTable';
import FilterBar from '../components/common/FilterBar';
import KpiCard from '../components/common/KpiCard';
import { ErrorBanner, LoadingSpinner, PageHeader, SampleDataBanner } from '../components/common/StateFeedback';
import { useAuth } from '../context/AuthContext';
import { extractItems, matchesDateRange } from '../hooks/dataUtils';

const REPORT_TYPES = [
  { key: 'ENERGY', label: 'Energy Report' },
  { key: 'MAINTENANCE', label: 'Maintenance Report' },
  { key: 'OCCUPANCY', label: 'Occupancy Report' },
  { key: 'SECURITY', label: 'Security Report' },
  { key: 'COST', label: 'Cost Optimization Report' },
  { key: 'INTELLIGENCE', label: 'Executive Intelligence Report' },
];

function triggerDownload(blob, filename) {
  const url = window.URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  a.click();
  window.URL.revokeObjectURL(url);
}

function formatSummaryLabel(key) {
  return key
    .replace(/([A-Z])/g, ' $1')
    .replace(/^./, (s) => s.toUpperCase())
    .trim();
}

export default function ReportsPage() {
  const { sampleMode, setSampleMode } = useAuth();
  const [loading, setLoading] = useState(true);
  const [exporting, setExporting] = useState('');
  const [error, setError] = useState('');
  const [reportType, setReportType] = useState('ENERGY');
  const [facilities, setFacilities] = useState([]);
  const [domainReport, setDomainReport] = useState(null);
  const [energyChartRows, setEnergyChartRows] = useState([]);
  const [costChartRows, setCostChartRows] = useState([]);
  const [page, setPage] = useState(0);

  const [facilityId, setFacilityId] = useState('');
  const [startDate, setStartDate] = useState('');
  const [endDate, setEndDate] = useState('');

  const buildSampleReport = useCallback((type, fId, sDate, eDate) => {
    const fMatch = (r) => !fId || r.facilityId === fId;
    const fName = fId ? SAMPLE_FACILITIES.find((f) => f.id === fId)?.name || fId : 'All Facilities';

    const energy = SAMPLE_ENERGY.filter((r) => fMatch(r) && matchesDateRange(r.recordedAt, sDate, eDate));
    const maint = SAMPLE_MAINTENANCE.filter((r) => fMatch(r) && matchesDateRange(r.recordedAt, sDate, eDate));
    const occ = SAMPLE_OCCUPANCY.filter((r) => fMatch(r) && matchesDateRange(r.recordedAt, sDate, eDate));
    const sec = SAMPLE_SECURITY.filter((r) => fMatch(r) && matchesDateRange(r.eventTime, sDate, eDate));
    const cost = SAMPLE_COST_REPORTS.filter((r) => fMatch(r) && matchesDateRange(r.reportPeriodStart, sDate, eDate));
    const alerts = SAMPLE_ALERTS.filter((r) => fMatch(r) && matchesDateRange(r.triggeredAt, sDate, eDate));
    const logs = SAMPLE_AGENT_LOGS.filter((r) => matchesDateRange(r.executedAt, sDate, eDate));
    const recs = SAMPLE_RECOMMENDATIONS.filter((r) => fMatch(r));

    setEnergyChartRows(energy);
    setCostChartRows(cost);

    if (type === 'ENERGY') {
      return {
        reportType: 'ENERGY',
        title: 'Energy Consumption & Wastage Report (Sample Preview)',
        facilityName: fName,
        summary: {
          readingsCount: energy.length,
          totalElectricityKwh: energy.reduce((s, r) => s + r.consumptionKwh, 0).toFixed(2),
          anomaliesDetected: energy.filter((r) => r.anomalyDetected).length,
          avgPowerFactor: (energy.reduce((s, r) => s + (r.powerFactor || 0.94), 0) / Math.max(1, energy.length)).toFixed(2),
        },
        columns: ['Facility', 'Zone', 'RecordedAt', 'ConsumptionKwh', 'PredictedKwh', 'Anomaly', 'Source'],
        rows: energy.map((e) => [e.facilityName, e.zoneName, e.recordedAt, e.consumptionKwh, e.predictedKwh, String(e.anomalyDetected), e.dataSource]),
      };
    }
    if (type === 'MAINTENANCE') {
      return {
        reportType: 'MAINTENANCE',
        title: 'Predictive Maintenance & Asset Health Report (Sample Preview)',
        facilityName: fName,
        summary: {
          inspectionsCount: maint.length,
          highOrCriticalCount: maint.filter((m) => m.riskLevel === 'HIGH' || m.riskLevel === 'CRITICAL').length,
          avgVibrationMmS: (maint.reduce((s, m) => s + m.vibrationMmS, 0) / Math.max(1, maint.length)).toFixed(2),
          avgTempC: (maint.reduce((s, m) => s + m.temperatureC, 0) / Math.max(1, maint.length)).toFixed(1),
        },
        columns: ['Facility', 'AssetTag', 'Type', 'TempC', 'VibrationMmS', 'FailureProb', 'RiskLevel', 'RulHours'],
        rows: maint.map((m) => [m.facilityName, m.assetTag, m.maintenanceType, m.temperatureC, m.vibrationMmS, m.failureProbability, m.riskLevel, m.estimatedRulHours]),
      };
    }
    if (type === 'OCCUPANCY') {
      return {
        reportType: 'OCCUPANCY',
        title: 'Occupancy & Space Utilization Report (Sample Preview)',
        facilityName: fName,
        summary: {
          recordsCount: occ.length,
          averageUtilizationPct: (occ.reduce((s, o) => s + o.utilizationPct, 0) / Math.max(1, occ.length)).toFixed(1),
          averageCo2Ppm: (occ.reduce((s, o) => s + o.co2Ppm, 0) / Math.max(1, occ.length)).toFixed(0),
          overcrowdedZonesCount: occ.filter((o) => o.utilizationPct >= 85).length,
        },
        columns: ['Facility', 'Zone', 'RecordedAt', 'Occupied', 'Capacity', 'UtilizationPct', 'Co2Ppm'],
        rows: occ.map((o) => [o.facilityName, o.zoneName, o.recordedAt, o.occupiedCount, o.capacity, o.utilizationPct, o.co2Ppm]),
      };
    }
    if (type === 'SECURITY') {
      return {
        reportType: 'SECURITY',
        title: 'Security Access & Anomaly Report (Sample Preview)',
        facilityName: fName,
        summary: {
          eventsCount: sec.length,
          highOrCriticalEvents: sec.filter((s) => s.severity === 'HIGH' || s.severity === 'CRITICAL').length,
          afterHoursEvents: sec.filter((s) => s.afterHours).length,
          doorForcedEvents: sec.filter((s) => s.eventType === 'DOOR_FORCED').length,
        },
        columns: ['Facility', 'Zone', 'EventTime', 'BadgeId', 'EventType', 'AfterHours', 'Severity'],
        rows: sec.map((s) => [s.facilityName, s.zoneName, s.eventTime, s.badgeId, s.eventType, String(s.afterHours), s.severity]),
      };
    }
    if (type === 'COST') {
      return {
        reportType: 'COST',
        title: 'Cost Optimization & OPEX Report (Sample Preview)',
        facilityName: fName,
        summary: {
          reportsCount: cost.length,
          totalOpexUsd: cost.reduce((s, c) => s + c.totalCostUsd, 0).toFixed(2),
          totalElectricityCostUsd: cost.reduce((s, c) => s + c.electricityCostUsd, 0).toFixed(2),
          projectedSavingsUsd: cost.reduce((s, c) => s + c.projectedSavingsUsd, 0).toFixed(2),
        },
        columns: ['Facility', 'PeriodStart', 'PeriodEnd', 'Tariff', 'ElectricityUsd', 'WaterUsd', 'MaintUsd', 'TotalUsd', 'SavingsUsd'],
        rows: cost.map((c) => [c.facilityName, c.reportPeriodStart, c.reportPeriodEnd, c.tariffTier, c.electricityCostUsd, c.waterCostUsd, c.maintenanceCostUsd, c.totalCostUsd, c.projectedSavingsUsd]),
      };
    }
    return {
      reportType: 'INTELLIGENCE',
      title: 'Executive Facility Intelligence Report (Sample Preview)',
      facilityName: fName,
      summary: {
        executionLogsCount: logs.length,
        alertsTriggeredInRange: alerts.length,
        recommendationsCount: recs.length,
        estimatedSavingsUsd: recs.reduce((s, r) => s + r.estimatedSavingsUsd, 0).toFixed(2),
      },
      columns: ['Facility', 'Agent', 'Status', 'Records', 'Recommendations', 'Alerts', 'DurationMs', 'Summary'],
      rows: logs.map((l) => [l.facilityName, l.agentName, l.executionStatus, l.inputRecordsProcessed, l.recommendationsGenerated, l.alertsTriggered, l.durationMs, l.summary]),
    };
  }, []);

  const loadSample = useCallback(() => {
    setSampleMode(true);
    setFacilities(SAMPLE_FACILITIES);
    setDomainReport(buildSampleReport(reportType, facilityId, startDate, endDate));
    setError('');
  }, [setSampleMode, buildSampleReport, reportType, facilityId, startDate, endDate]);

  const loadData = useCallback(async () => {
    setPage(0);
    if (sampleMode) {
      loadSample();
      setLoading(false);
      return;
    }
    setLoading(true);
    setError('');
    try {
      const [fRes, reportRes, eRes, cRes] = await Promise.all([
        facilityService.listFacilities({ page: 0, size: 100 }),
        governanceService.getDomainReport({ reportType, facilityId, startDate, endDate }),
        operationsService.listEnergyUsage({ facilityId: facilityId || undefined, page: 0, size: 100 }),
        operationsService.listCostReports({ facilityId: facilityId || undefined, page: 0, size: 100 }),
      ]);
      setFacilities(extractItems(fRes));
      setDomainReport(reportRes.data);
      setEnergyChartRows(extractItems(eRes).filter((r) => matchesDateRange(r.recordedAt, startDate, endDate)));
      setCostChartRows(extractItems(cRes).filter((r) => matchesDateRange(r.reportPeriodStart, startDate, endDate)));
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [sampleMode, loadSample, reportType, facilityId, startDate, endDate]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const handleExportCsv = async () => {
    setExporting('csv');
    try {
      let blob;
      if (sampleMode && domainReport) {
        const lines = [domainReport.columns, ...domainReport.rows].map((row) =>
          row.map((cell) => `"${String(cell ?? '').replace(/"/g, '""')}"`).join(',')
        );
        blob = new Blob([lines.join('\n')], { type: 'text/csv' });
      } else {
        blob = await governanceService.exportSummaryCsv({ reportType, facilityId, startDate, endDate });
      }
      triggerDownload(blob, `facilityops-${reportType.toLowerCase()}-report.csv`);
    } catch (err) {
      setError(err.message);
    } finally {
      setExporting('');
    }
  };

  const handleExportPdf = async () => {
    if (sampleMode) {
      window.print();
      return;
    }
    setExporting('pdf');
    try {
      const blob = await governanceService.exportSummaryPdf({ reportType, facilityId, startDate, endDate });
      triggerDownload(blob, `facilityops-${reportType.toLowerCase()}-report.pdf`);
    } catch (err) {
      setError(err.message);
    } finally {
      setExporting('');
    }
  };

  const kpiCards = useMemo(() => {
    const entries = Object.entries(domainReport?.summary || {});
    const accents = ['text-cyan-400', 'text-violet-400', 'text-emerald-400', 'text-amber-400'];
    return entries.slice(0, 4).map(([k, v], idx) => ({
      title: formatSummaryLabel(k),
      value: String(v),
      accent: accents[idx % accents.length],
    }));
  }, [domainReport]);

  const tableColumns = useMemo(
    () => (domainReport?.columns || []).map((col, idx) => ({ key: `c${idx}`, label: col })),
    [domainReport]
  );

  const tableRows = useMemo(
    () =>
      (domainReport?.rows || []).map((vals, rIdx) => {
        const obj = { id: `row-${rIdx}` };
        vals.forEach((v, cIdx) => {
          obj[`c${cIdx}`] = String(v ?? '');
        });
        return obj;
      }),
    [domainReport]
  );

  const costPieData = [
    { category: 'Electricity', amount: Math.round(costChartRows.reduce((s, r) => s + (Number(r.electricityCostUsd) || 0), 0) * 100) / 100 },
    { category: 'Water', amount: Math.round(costChartRows.reduce((s, r) => s + (Number(r.waterCostUsd) || 0), 0) * 100) / 100 },
    { category: 'Maintenance', amount: Math.round(costChartRows.reduce((s, r) => s + (Number(r.maintenanceCostUsd) || 0), 0) * 100) / 100 },
    { category: 'Operational', amount: Math.round(costChartRows.reduce((s, r) => s + (Number(r.operationalCostUsd) || 0), 0) * 100) / 100 },
  ].filter((x) => x.amount > 0);

  return (
    <div>
      <PageHeader
        title="Reports & Analytics"
        subtitle="Generate Energy, Maintenance, Occupancy, Security, Cost, and Executive Intelligence reports with CSV & PDF export"
        action={
          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={handleExportCsv}
              disabled={Boolean(exporting)}
              className="inline-flex items-center gap-2 px-3.5 py-2 rounded-lg bg-cyan-500 hover:bg-cyan-400 disabled:opacity-50 text-slate-950 text-xs font-semibold"
            >
              <Download className="w-4 h-4" />
              {exporting === 'csv' ? 'Exporting CSV...' : 'Export CSV'}
            </button>
            <button
              type="button"
              onClick={handleExportPdf}
              disabled={Boolean(exporting)}
              className="inline-flex items-center gap-2 px-3.5 py-2 rounded-lg bg-indigo-500 hover:bg-indigo-400 disabled:opacity-50 text-white text-xs font-semibold"
            >
              <FileText className="w-4 h-4" />
              {exporting === 'pdf' ? 'Exporting PDF...' : 'Export PDF'}
            </button>
          </div>
        }
      />

      <SampleDataBanner visible={sampleMode} />
      <ErrorBanner message={error} onRetry={loadData} onEnableSample={loadSample} />

      <div className="flex flex-wrap gap-2 mb-4">
        {REPORT_TYPES.map((rt) => (
          <button
            key={rt.key}
            type="button"
            onClick={() => setReportType(rt.key)}
            className={`px-3 py-1.5 rounded-lg text-xs font-medium border transition-colors ${
              reportType === rt.key
                ? 'bg-cyan-500/20 text-cyan-300 border-cyan-500/50'
                : 'bg-slate-900 text-slate-400 border-slate-800 hover:text-slate-200'
            }`}
          >
            {rt.label}
          </button>
        ))}
      </div>

      <FilterBar
        facilities={facilities}
        selectedFacility={facilityId}
        onFacilityChange={setFacilityId}
        startDate={startDate}
        endDate={endDate}
        onStartDateChange={setStartDate}
        onEndDateChange={setEndDate}
        onReset={() => {
          setFacilityId('');
          setStartDate('');
          setEndDate('');
        }}
      />

      {loading ? (
        <LoadingSpinner />
      ) : (
        <>
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4 mb-6">
            {kpiCards.map((k) => (
              <KpiCard key={k.title} title={k.title} value={k.value} icon={FileBarChart} accent={k.accent} />
            ))}
          </div>

          <div className="mb-6">
            <h2 className="text-sm font-semibold text-slate-200 mb-3">
              {domainReport?.title || 'Report Preview'} ({tableRows.length} rows)
            </h2>
            <DataTable
              columns={tableColumns}
              rows={tableRows}
              page={page}
              pageSize={8}
              onPageChange={setPage}
              emptyMessage="No records found for this report type and date range."
            />
          </div>

          <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
            <ChartCard title="Energy Usage in Report Window" subtitle="Filtered consumption vs peak demand">
              <DailyEnergyChart
                data={energyChartRows.map((r) => ({
                  label: String(r.recordedAt).slice(5, 10),
                  consumptionKwh: r.consumptionKwh,
                  peakDemandKw: r.peakDemandKw,
                }))}
              />
            </ChartCard>
            <ChartCard title="OPEX Cost Share in Report Window" subtitle="Utilities & maintenance distribution">
              <CostDistributionChart data={costPieData} />
            </ChartCard>
          </div>
        </>
      )}
    </div>
  );
}
