import React, { useCallback, useEffect, useMemo, useState } from 'react';
import {
  Activity,
  Building2,
  Cpu,
  DollarSign,
  Gauge,
  PiggyBank,
  Play,
  RefreshCw,
  ShieldAlert,
  Users,
  Wrench,
  Zap,
} from 'lucide-react';
import { facilityService } from '../api/facilityService';
import { governanceService } from '../api/governanceService';
import { operationsService } from '../api/operationsService';
import {
  SAMPLE_ASSETS,
  SAMPLE_COST_REPORTS,
  SAMPLE_ENERGY,
  SAMPLE_FACILITIES,
  SAMPLE_MAINTENANCE,
  SAMPLE_MONTHLY_ENERGY,
  SAMPLE_OCCUPANCY,
  SAMPLE_SECURITY,
} from '../api/sampleData';
import {
  ChartCard,
  CostDistributionChart,
  DailyEnergyChart,
  EquipmentHealthPieChart,
  MonthlyEnergyTrendChart,
  OccupancyTrendChart,
  SecurityDistributionChart,
} from '../components/charts/FacilityCharts';
import { DataOriginBadge } from '../components/common/Badges';
import FilterBar from '../components/common/FilterBar';
import KpiCard from '../components/common/KpiCard';
import { ErrorBanner, LoadingSpinner, PageHeader, SampleDataBanner } from '../components/common/StateFeedback';
import { useAuth } from '../context/AuthContext';
import { extractItems, matchesDateRange } from '../hooks/dataUtils';

export default function MainDashboardPage() {
  const { sampleMode, setSampleMode, hasRole } = useAuth();
  const [loading, setLoading] = useState(true);
  const [orchestrating, setOrchestrating] = useState(false);
  const [error, setError] = useState('');
  const [statusMessage, setStatusMessage] = useState('');

  const [selectedFacility, setSelectedFacility] = useState('');
  const [startDate, setStartDate] = useState('');
  const [endDate, setEndDate] = useState('');

  const [facilities, setFacilities] = useState([]);
  const [assets, setAssets] = useState([]);
  const [energy, setEnergy] = useState([]);
  const [maintenance, setMaintenance] = useState([]);
  const [occupancy, setOccupancy] = useState([]);
  const [security, setSecurity] = useState([]);
  const [costReports, setCostReports] = useState([]);

  const loadSample = useCallback(() => {
    setSampleMode(true);
    setFacilities(SAMPLE_FACILITIES);
    setAssets(SAMPLE_ASSETS);
    setEnergy(SAMPLE_ENERGY);
    setMaintenance(SAMPLE_MAINTENANCE);
    setOccupancy(SAMPLE_OCCUPANCY);
    setSecurity(SAMPLE_SECURITY);
    setCostReports(SAMPLE_COST_REPORTS);
    setError('');
  }, [setSampleMode]);

  const loadLive = useCallback(async () => {
    if (sampleMode) {
      loadSample();
      setLoading(false);
      return;
    }
    setLoading(true);
    setError('');
    try {
      const [fRes, aRes, eRes, mRes, oRes, sRes, cRes] = await Promise.all([
        facilityService.listFacilities({ page: 0, size: 100 }),
        facilityService.listAssets({ page: 0, size: 100 }),
        operationsService.listEnergyUsage({ page: 0, size: 100 }),
        operationsService.listMaintenanceRecords({ page: 0, size: 100 }),
        operationsService.listOccupancyRecords({ page: 0, size: 100 }),
        operationsService.listSecurityEvents({ page: 0, size: 100 }),
        operationsService.listCostReports({ page: 0, size: 100 }),
      ]);
      setFacilities(extractItems(fRes));
      setAssets(extractItems(aRes));
      setEnergy(extractItems(eRes));
      setMaintenance(extractItems(mRes));
      setOccupancy(extractItems(oRes));
      setSecurity(extractItems(sRes));
      setCostReports(extractItems(cRes));
    } catch (err) {
      setError(err.message || 'Unable to fetch dashboard data from Spring Boot API.');
    } finally {
      setLoading(false);
    }
  }, [sampleMode, loadSample]);

  useEffect(() => {
    loadLive();
  }, [loadLive]);

  const handleOrchestrate = async () => {
    setOrchestrating(true);
    setStatusMessage('');
    setError('');
    try {
      if (sampleMode) {
        setStatusMessage('Sample Preview: Intelligence Engine cycle simulated across 5 domain agents.');
      } else {
        await governanceService.orchestrateAgents(selectedFacility || undefined);
        setStatusMessage('Agent orchestration completed successfully.');
        await loadLive();
      }
    } catch (err) {
      setError(err.message);
    } finally {
      setOrchestrating(false);
    }
  };

  // Filtered datasets computed dynamically (no hardcoded KPIs)
  const filteredFacilities = useMemo(
    () => (selectedFacility ? facilities.filter((f) => f.id === selectedFacility) : facilities),
    [facilities, selectedFacility]
  );

  const filteredAssets = useMemo(
    () => (selectedFacility ? assets.filter((a) => a.facilityId === selectedFacility) : assets),
    [assets, selectedFacility]
  );

  const filteredEnergy = useMemo(
    () =>
      energy.filter(
        (r) =>
          (!selectedFacility || r.facilityId === selectedFacility) &&
          matchesDateRange(r.recordedAt, startDate, endDate)
      ),
    [energy, selectedFacility, startDate, endDate]
  );

  const filteredMaintenance = useMemo(
    () =>
      maintenance.filter(
        (r) =>
          (!selectedFacility || r.facilityId === selectedFacility) &&
          matchesDateRange(r.recordedAt, startDate, endDate)
      ),
    [maintenance, selectedFacility, startDate, endDate]
  );

  const filteredOccupancy = useMemo(
    () =>
      occupancy.filter(
        (r) =>
          (!selectedFacility || r.facilityId === selectedFacility) &&
          matchesDateRange(r.recordedAt, startDate, endDate)
      ),
    [occupancy, selectedFacility, startDate, endDate]
  );

  const filteredSecurity = useMemo(
    () =>
      security.filter(
        (r) =>
          (!selectedFacility || r.facilityId === selectedFacility) &&
          matchesDateRange(r.eventTime, startDate, endDate)
      ),
    [security, selectedFacility, startDate, endDate]
  );

  const filteredCost = useMemo(
    () =>
      costReports.filter(
        (r) =>
          (!selectedFacility || r.facilityId === selectedFacility) &&
          matchesDateRange(r.reportPeriodStart, startDate, endDate)
      ),
    [costReports, selectedFacility, startDate, endDate]
  );

  // 9 Computed KPIs
  const kpis = useMemo(() => {
    const totalEnergyKwh = filteredEnergy.reduce((sum, r) => sum + (Number(r.consumptionKwh) || 0), 0);
    const anomalyCount = filteredEnergy.filter((r) => r.anomalyDetected).length;
    const avgPowerFactor =
      filteredEnergy.length > 0
        ? filteredEnergy.reduce((s, r) => s + (Number(r.powerFactor) || 0.9), 0) / filteredEnergy.length
        : 0;
    const efficiencyScore =
      filteredEnergy.length > 0
        ? Math.max(0, Math.min(100, Math.round((avgPowerFactor * 100 - anomalyCount * 4.5) * 10) / 10))
        : 0;

    const maintRequired = filteredAssets.filter((a) => a.status === 'WARNING' || a.status === 'FAULT').length;
    const avgOccupancyPct =
      filteredOccupancy.length > 0
        ? filteredOccupancy.reduce((s, r) => s + (Number(r.utilizationPct) || 0), 0) / filteredOccupancy.length
        : 0;

    const totalOpex = filteredCost.reduce((s, r) => s + (Number(r.totalCostUsd) || 0), 0);
    const totalSavings = filteredCost.reduce((s, r) => s + (Number(r.projectedSavingsUsd) || 0), 0);

    return {
      totalFacilities: filteredFacilities.length,
      totalEnergyKwh: totalEnergyKwh.toFixed(1),
      efficiencyScore: filteredEnergy.length > 0 ? `${efficiencyScore}%` : '--',
      assetsMonitored: filteredAssets.length,
      maintRequired,
      occupancyPct: filteredOccupancy.length > 0 ? `${avgOccupancyPct.toFixed(1)}%` : '--',
      securityEvents: filteredSecurity.length,
      totalOpex: `$${totalOpex.toFixed(2)}`,
      potentialSavings: `$${totalSavings.toFixed(2)}`,
    };
  }, [filteredFacilities, filteredAssets, filteredEnergy, filteredOccupancy, filteredSecurity, filteredCost]);

  // Chart data derivations
  const dailyEnergyData = useMemo(
    () =>
      filteredEnergy.map((r) => ({
        label: String(r.recordedAt || '').slice(5, 10) || r.zoneName,
        consumptionKwh: r.consumptionKwh,
        peakDemandKw: r.peakDemandKw,
      })),
    [filteredEnergy]
  );

  const monthlyEnergyData = useMemo(() => {
    if (sampleMode) return SAMPLE_MONTHLY_ENERGY;
    const byMonth = {};
    filteredEnergy.forEach((r) => {
      const m = String(r.recordedAt || '').slice(0, 7) || 'Current';
      byMonth[m] = byMonth[m] || { month: m, actualKwh: 0, targetKwh: 0 };
      byMonth[m].actualKwh += Number(r.consumptionKwh) || 0;
      byMonth[m].targetKwh += Number(r.predictedKwh) || Number(r.consumptionKwh) || 0;
    });
    return Object.values(byMonth);
  }, [filteredEnergy, sampleMode]);

  const equipmentHealthData = useMemo(() => {
    const counts = { OPERATIONAL: 0, WARNING: 0, FAULT: 0 };
    filteredAssets.forEach((a) => {
      counts[a.status] = (counts[a.status] || 0) + 1;
    });
    return [
      { name: 'Operational', value: counts.OPERATIONAL || 0, color: '#34d399' },
      { name: 'Warning', value: counts.WARNING || 0, color: '#fbbf24' },
      { name: 'Fault', value: counts.FAULT || 0, color: '#f87171' },
    ].filter((d) => d.value > 0);
  }, [filteredAssets]);

  const occupancyTrendData = useMemo(
    () =>
      filteredOccupancy.map((r) => ({
        label: `${String(r.recordedAt || '').slice(5, 10)} ${r.zoneName.split(' ')[0]}`,
        utilizationPct: r.utilizationPct,
      })),
    [filteredOccupancy]
  );

  const securityDistData = useMemo(() => {
    const counts = {};
    filteredSecurity.forEach((s) => {
      counts[s.eventType] = (counts[s.eventType] || 0) + 1;
    });
    return Object.entries(counts).map(([eventType, count]) => ({ eventType, count }));
  }, [filteredSecurity]);

  const costDistData = useMemo(() => {
    const sums = { Electricity: 0, Water: 0, Maintenance: 0, Operational: 0 };
    filteredCost.forEach((c) => {
      sums.Electricity += Number(c.electricityCostUsd) || 0;
      sums.Water += Number(c.waterCostUsd) || 0;
      sums.Maintenance += Number(c.maintenanceCostUsd) || 0;
      sums.Operational += Number(c.operationalCostUsd) || 0;
    });
    return Object.entries(sums)
      .map(([category, amount]) => ({ category, amount: Math.round(amount * 100) / 100 }))
      .filter((d) => d.amount > 0);
  }, [filteredCost]);

  return (
    <div>
      <PageHeader
        title="Main Facility Operations Dashboard"
        subtitle="Unified building telemetry, asset health, occupancy, security & operational expenditure"
        action={
          <>
            <button
              type="button"
              onClick={loadLive}
              className="inline-flex items-center gap-1.5 px-3 py-2 rounded-lg bg-slate-800 hover:bg-slate-700 text-xs font-medium text-slate-200 border border-slate-700"
            >
              <RefreshCw className="w-3.5 h-3.5" />
              Refresh
            </button>
            {hasRole('ADMIN', 'FACILITY_MANAGER') && (
              <button
                type="button"
                onClick={handleOrchestrate}
                disabled={orchestrating}
                className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg bg-cyan-500 hover:bg-cyan-400 disabled:opacity-50 text-slate-950 text-xs font-semibold"
              >
                <Play className="w-3.5 h-3.5" />
                {orchestrating ? 'Running Agents...' : 'Run Agent Orchestration'}
              </button>
            )}
          </>
        }
      />

      <SampleDataBanner visible={sampleMode} />
      <ErrorBanner message={error} onRetry={loadLive} onEnableSample={loadSample} />
      {statusMessage && (
        <div className="mb-5 p-3 rounded-xl bg-emerald-500/10 border border-emerald-500/30 text-xs text-emerald-200 flex items-center gap-2">
          <Cpu className="w-4 h-4 text-emerald-400" />
          <span>{statusMessage}</span>
        </div>
      )}

      <FilterBar
        facilities={facilities}
        selectedFacility={selectedFacility}
        onFacilityChange={setSelectedFacility}
        startDate={startDate}
        endDate={endDate}
        onStartDateChange={setStartDate}
        onEndDateChange={setEndDate}
        onReset={() => {
          setSelectedFacility('');
          setStartDate('');
          setEndDate('');
        }}
      />

      {loading ? (
        <LoadingSpinner />
      ) : (
        <>
          {/* 9 Required KPI Cards */}
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4 mb-6">
            <KpiCard title="Total Facilities" value={kpis.totalFacilities} subtitle="Monitored sites" icon={Building2} accent="text-cyan-400" />
            <KpiCard title="Total Energy Consumption" value={`${kpis.totalEnergyKwh} kWh`} subtitle="Filtered window total" icon={Zap} accent="text-amber-400" />
            <KpiCard title="Energy Efficiency Score" value={kpis.efficiencyScore} subtitle="Power factor & anomaly index" icon={Gauge} accent="text-emerald-400" />
            <KpiCard title="Assets Monitored" value={kpis.assetsMonitored} subtitle="HVAC, Chillers, Panels, Generators" icon={Activity} accent="text-sky-400" />
            <KpiCard title="Equipment Requiring Maintenance" value={kpis.maintRequired} subtitle="Assets in WARNING or FAULT state" icon={Wrench} accent="text-orange-400" />
            <KpiCard title="Occupancy Percentage" value={kpis.occupancyPct} subtitle="Average zone utilization" icon={Users} accent="text-emerald-400" />
            <KpiCard title="Security Events" value={kpis.securityEvents} subtitle="Access & door events logged" icon={ShieldAlert} accent="text-red-400" />
            <KpiCard title="Operational Expenditure" value={kpis.totalOpex} subtitle="Electricity, water, maint. & ops" icon={DollarSign} accent="text-violet-400" />
            <KpiCard title="Potential Cost Savings" value={kpis.potentialSavings} subtitle="Identified optimization delta" icon={PiggyBank} accent="text-emerald-400" />
          </div>

          {/* 6 Required Charts */}
          <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
            <ChartCard
              title="Daily Energy Usage"
              subtitle="Consumption (kWh) & Peak Demand (kW)"
              badge={<DataOriginBadge source={sampleMode ? 'SAMPLE_SYNTHETIC_IOT' : 'LIVE_TELEMETRY'} />}
            >
              <DailyEnergyChart data={dailyEnergyData} />
            </ChartCard>

            <ChartCard
              title="Monthly Energy Trends"
              subtitle="Actual / Simulated consumption vs. efficiency baseline"
              badge={<DataOriginBadge source={sampleMode ? 'SAMPLE_TREND' : 'LIVE_TREND'} />}
            >
              <MonthlyEnergyTrendChart data={monthlyEnergyData} />
            </ChartCard>

            <ChartCard title="Equipment Health Distribution" subtitle="Asset operational status breakdown">
              <EquipmentHealthPieChart data={equipmentHealthData} />
            </ChartCard>

            <ChartCard title="Occupancy Trends" subtitle="Zone utilization percentage over time">
              <OccupancyTrendChart data={occupancyTrendData} />
            </ChartCard>

            <ChartCard title="Security Event Distribution" subtitle="Events grouped by access event category">
              <SecurityDistributionChart data={securityDistData} />
            </ChartCard>

            <ChartCard title="Operational Cost Distribution" subtitle="Expenditure share across utilities & maintenance (USD)">
              <CostDistributionChart data={costDistData} />
            </ChartCard>
          </div>
        </>
      )}
    </div>
  );
}
