// Explicitly labelled sample data used ONLY when Sample Preview Mode is active
// (e.g., when Spring Boot backend is unreachable). Never used when live API succeeds.

export const SAMPLE_FACILITIES = [
  {
    id: '11111111-1111-1111-1111-111111111101',
    code: 'TOWER-A',
    name: 'Infosys Innovation Tower A',
    facilityType: 'OFFICE_TOWER',
    city: 'Bengaluru',
    address: '44 Electronics City Phase 1',
    totalAreaSqft: 145000,
    floors: 8,
    maxOccupancy: 950,
    status: 'ACTIVE',
  },
  {
    id: '11111111-1111-1111-1111-111111111102',
    code: 'DC-WEST',
    name: 'Campus Core Data Center',
    facilityType: 'DATA_CENTER',
    city: 'Pune',
    address: 'Hinjewadi Phase 2 Block C',
    totalAreaSqft: 48000,
    floors: 3,
    maxOccupancy: 120,
    status: 'ACTIVE',
  },
  {
    id: '11111111-1111-1111-1111-111111111103',
    code: 'HUB-HYD',
    name: 'Hyderabad Engineering Hub',
    facilityType: 'CAMPUS',
    city: 'Hyderabad',
    address: 'Gachibowli IT Park',
    totalAreaSqft: 98000,
    floors: 6,
    maxOccupancy: 640,
    status: 'MAINTENANCE',
  },
];

export const SAMPLE_ASSETS = [
  { id: '22222222-2222-2222-2222-222222222201', facilityId: '11111111-1111-1111-1111-111111111101', facilityName: 'Infosys Innovation Tower A', assetTag: 'CHILLER-01', name: 'Centrifugal Chiller Unit 1', assetType: 'HVAC_CHILLER', zoneName: 'Central HVAC Plant', manufacturer: 'Trane', ratedPowerKw: 210, status: 'WARNING' },
  { id: '22222222-2222-2222-2222-222222222202', facilityId: '11111111-1111-1111-1111-111111111101', facilityName: 'Infosys Innovation Tower A', assetTag: 'AHU-F3-01', name: 'Air Handling Unit Floor 3', assetType: 'AHU', zoneName: 'Engineering Bay Floor 3', manufacturer: 'Carrier', ratedPowerKw: 45, status: 'OPERATIONAL' },
  { id: '22222222-2222-2222-2222-222222222203', facilityId: '11111111-1111-1111-1111-111111111101', facilityName: 'Infosys Innovation Tower A', assetTag: 'PANEL-LOBBY-01', name: 'Main Atrium Access Panel', assetType: 'ACCESS_PANEL', zoneName: 'Main Lobby', manufacturer: 'Honeywell', ratedPowerKw: 2.5, status: 'OPERATIONAL' },
  { id: '22222222-2222-2222-2222-222222222204', facilityId: '11111111-1111-1111-1111-111111111102', facilityName: 'Campus Core Data Center', assetTag: 'CRAC-DC-01', name: 'Precision Cooling Unit 1', assetType: 'HVAC_CHILLER', zoneName: 'Server Hall A', manufacturer: 'Vertiv', ratedPowerKw: 85, status: 'OPERATIONAL' },
  { id: '22222222-2222-2222-2222-222222222205', facilityId: '11111111-1111-1111-1111-111111111103', facilityName: 'Hyderabad Engineering Hub', assetTag: 'GEN-HYD-01', name: 'Backup Diesel Generator 1', assetType: 'GENERATOR', zoneName: 'Utility Yard', manufacturer: 'Cummins', ratedPowerKw: 350, status: 'FAULT' },
];

export const SAMPLE_ENERGY = [
  { id: 'e-1', facilityId: '11111111-1111-1111-1111-111111111101', facilityName: 'Infosys Innovation Tower A', assetTag: 'CHILLER-01', zoneName: 'Central HVAC Plant', recordedAt: '2026-12-06T10:00:00Z', consumptionKwh: 178.4, predictedKwh: 170.2, peakDemandKw: 192.0, powerFactor: 0.94, outdoorTempC: 31.2, anomalyDetected: false, dataSource: 'SAMPLE_SYNTHETIC_IOT' },
  { id: 'e-2', facilityId: '11111111-1111-1111-1111-111111111101', facilityName: 'Infosys Innovation Tower A', assetTag: 'CHILLER-01', zoneName: 'Central HVAC Plant', recordedAt: '2026-12-07T14:00:00Z', consumptionKwh: 246.9, predictedKwh: 174.5, peakDemandKw: 258.0, powerFactor: 0.89, outdoorTempC: 32.0, anomalyDetected: true, dataSource: 'SAMPLE_SYNTHETIC_IOT' },
  { id: 'e-3', facilityId: '11111111-1111-1111-1111-111111111101', facilityName: 'Infosys Innovation Tower A', assetTag: 'AHU-F3-01', zoneName: 'Engineering Bay Floor 3', recordedAt: '2026-12-08T11:00:00Z', consumptionKwh: 141.2, predictedKwh: 144.0, peakDemandKw: 156.5, powerFactor: 0.96, outdoorTempC: 30.1, anomalyDetected: false, dataSource: 'SAMPLE_SYNTHETIC_IOT' },
  { id: 'e-4', facilityId: '11111111-1111-1111-1111-111111111102', facilityName: 'Campus Core Data Center', assetTag: 'CRAC-DC-01', zoneName: 'Server Hall A', recordedAt: '2026-12-09T09:00:00Z', consumptionKwh: 211.5, predictedKwh: 208.0, peakDemandKw: 224.0, powerFactor: 0.97, outdoorTempC: 28.4, anomalyDetected: false, dataSource: 'SAMPLE_SYNTHETIC_IOT' },
  { id: 'e-5', facilityId: '11111111-1111-1111-1111-111111111103', facilityName: 'Hyderabad Engineering Hub', assetTag: 'GEN-HYD-01', zoneName: 'Utility Yard', recordedAt: '2026-12-10T15:00:00Z', consumptionKwh: 194.0, predictedKwh: 162.4, peakDemandKw: 210.0, powerFactor: 0.90, outdoorTempC: 33.1, anomalyDetected: true, dataSource: 'SAMPLE_SYNTHETIC_IOT' },
  { id: 'e-6', facilityId: '11111111-1111-1111-1111-111111111101', facilityName: 'Infosys Innovation Tower A', assetTag: 'CHILLER-01', zoneName: 'Central HVAC Plant', recordedAt: '2026-12-11T12:00:00Z', consumptionKwh: 168.7, predictedKwh: 169.5, peakDemandKw: 181.0, powerFactor: 0.95, outdoorTempC: 29.8, anomalyDetected: false, dataSource: 'SAMPLE_SYNTHETIC_IOT' },
];

export const SAMPLE_MONTHLY_ENERGY = [
  { month: 'Jul', actualKwh: 31200, targetKwh: 30500 },
  { month: 'Aug', actualKwh: 33400, targetKwh: 31800 },
  { month: 'Sep', actualKwh: 29800, targetKwh: 29500 },
  { month: 'Oct', actualKwh: 27900, targetKwh: 28000 },
  { month: 'Nov', actualKwh: 26400, targetKwh: 26800 },
  { month: 'Dec', actualKwh: 25100, targetKwh: 25500 },
];

export const SAMPLE_MAINTENANCE = [
  { id: 'm-1', facilityId: '11111111-1111-1111-1111-111111111101', facilityName: 'Infosys Innovation Tower A', assetTag: 'CHILLER-01', recordedAt: '2026-12-11T10:15:00Z', maintenanceType: 'PREDICTIVE', vibrationMmS: 7.4, temperatureC: 61.5, pressureBar: 8.6, runtimeHours: 6120, failureProbability: 0.68, estimatedRulHours: 240, riskLevel: 'HIGH', notes: 'Elevated bearing vibration detected.', dataSource: 'SAMPLE_SYNTHETIC_IOT' },
  { id: 'm-2', facilityId: '11111111-1111-1111-1111-111111111101', facilityName: 'Infosys Innovation Tower A', assetTag: 'AHU-F3-01', recordedAt: '2026-12-11T09:00:00Z', maintenanceType: 'INSPECTION', vibrationMmS: 1.6, temperatureC: 37.2, pressureBar: 5.2, runtimeHours: 3150, failureProbability: 0.08, estimatedRulHours: 3800, riskLevel: 'LOW', notes: 'Operating within normal envelope.', dataSource: 'SAMPLE_SYNTHETIC_IOT' },
  { id: 'm-3', facilityId: '11111111-1111-1111-1111-111111111103', facilityName: 'Hyderabad Engineering Hub', assetTag: 'GEN-HYD-01', recordedAt: '2026-12-11T14:30:00Z', maintenanceType: 'CORRECTIVE', vibrationMmS: 9.8, temperatureC: 76.4, pressureBar: 9.4, runtimeHours: 7450, failureProbability: 0.89, estimatedRulHours: 65, riskLevel: 'CRITICAL', notes: 'Thermal overload on alternator windings.', dataSource: 'SAMPLE_SYNTHETIC_IOT' },
  { id: 'm-4', facilityId: '11111111-1111-1111-1111-111111111102', facilityName: 'Campus Core Data Center', assetTag: 'CRAC-DC-01', recordedAt: '2026-12-10T16:45:00Z', maintenanceType: 'PREVENTIVE', vibrationMmS: 2.3, temperatureC: 41.0, pressureBar: 6.1, runtimeHours: 4020, failureProbability: 0.14, estimatedRulHours: 2900, riskLevel: 'LOW', notes: 'Filter replacement completed.', dataSource: 'SAMPLE_SYNTHETIC_IOT' },
];

export const SAMPLE_WORK_ORDERS = [
  { id: 'wo-1', facilityId: '11111111-1111-1111-1111-111111111101', assetId: '22222222-2222-2222-2222-222222222201', assetTag: 'CHILLER-01', workOrderNumber: 'WO-2026-0001', title: 'Inspect CHILLER-01 Bearing & Condenser', description: 'Inspect rotor bearings and clean condenser coils.', priority: 'HIGH', status: 'OPEN', source: 'AGENT_PREDICTION', estimatedCostUsd: 480, dueDate: '2026-12-14T12:00:00Z' },
  { id: 'wo-2', facilityId: '11111111-1111-1111-1111-111111111103', assetId: '22222222-2222-2222-2222-222222222205', assetTag: 'GEN-HYD-01', workOrderNumber: 'WO-2026-0002', title: 'Emergency Alternator Service GEN-HYD-01', description: 'Check cooling fan and winding insulation.', priority: 'URGENT', status: 'IN_PROGRESS', source: 'ALERT_RULE', estimatedCostUsd: 920, dueDate: '2026-12-12T18:00:00Z' },
];

export const SAMPLE_OCCUPANCY = [
  { id: 'o-1', facilityId: '11111111-1111-1111-1111-111111111101', facilityName: 'Infosys Innovation Tower A', zoneName: 'Engineering Bay Floor 3', recordedAt: '2026-12-08T10:00:00Z', occupiedCount: 152, capacity: 220, utilizationPct: 69.1, co2Ppm: 840, temperatureC: 22.8, humidityPct: 46.5, lightLux: 450, predictedOccupiedCount: 158, dataSource: 'SAMPLE_SYNTHETIC_IOT' },
  { id: 'o-2', facilityId: '11111111-1111-1111-1111-111111111101', facilityName: 'Infosys Innovation Tower A', zoneName: 'Main Lobby', recordedAt: '2026-12-09T11:00:00Z', occupiedCount: 28, capacity: 140, utilizationPct: 20.0, co2Ppm: 495, temperatureC: 23.1, humidityPct: 48.0, lightLux: 390, predictedOccupiedCount: 24, dataSource: 'SAMPLE_SYNTHETIC_IOT' },
  { id: 'o-3', facilityId: '11111111-1111-1111-1111-111111111102', facilityName: 'Campus Core Data Center', zoneName: 'Server Hall A', recordedAt: '2026-12-10T14:00:00Z', occupiedCount: 4, capacity: 25, utilizationPct: 16.0, co2Ppm: 430, temperatureC: 19.5, humidityPct: 42.0, lightLux: 300, predictedOccupiedCount: 3, dataSource: 'SAMPLE_SYNTHETIC_IOT' },
  { id: 'o-4', facilityId: '11111111-1111-1111-1111-111111111103', facilityName: 'Hyderabad Engineering Hub', zoneName: 'Collaboration Wing', recordedAt: '2026-12-11T15:00:00Z', occupiedCount: 185, capacity: 240, utilizationPct: 77.1, co2Ppm: 910, temperatureC: 23.4, humidityPct: 49.0, lightLux: 480, predictedOccupiedCount: 178, dataSource: 'SAMPLE_SYNTHETIC_IOT' },
];

export const SAMPLE_SECURITY = [
  { id: 's-1', facilityId: '11111111-1111-1111-1111-111111111101', facilityName: 'Infosys Innovation Tower A', zoneName: 'Main Lobby', eventTime: '2026-12-11T08:40:00Z', badgeId: 'EMP-1042', eventType: 'ENTRY_GRANTED', afterHours: false, doorHeldSeconds: 4.2, anomalyScore: 0.09, severity: 'LOW', description: 'Routine morning badge entry.', dataSource: 'SAMPLE_SYNTHETIC_IOT' },
  { id: 's-2', facilityId: '11111111-1111-1111-1111-111111111102', facilityName: 'Campus Core Data Center', zoneName: 'Server Hall A', eventTime: '2026-12-11T02:15:00Z', badgeId: 'UNKNOWN', eventType: 'DOOR_FORCED', afterHours: true, doorHeldSeconds: 38.5, anomalyScore: 0.91, severity: 'CRITICAL', description: 'Unbadged forced-entry event detected.', dataSource: 'SAMPLE_SYNTHETIC_IOT' },
  { id: 's-3', facilityId: '11111111-1111-1111-1111-111111111101', facilityName: 'Infosys Innovation Tower A', zoneName: 'Central HVAC Plant', eventTime: '2026-12-10T22:50:00Z', badgeId: 'EMP-2019', eventType: 'AFTER_HOURS_ACCESS', afterHours: true, doorHeldSeconds: 18.0, anomalyScore: 0.64, severity: 'HIGH', description: 'Late-night badge entry into mechanical plant.', dataSource: 'SAMPLE_SYNTHETIC_IOT' },
  { id: 's-4', facilityId: '11111111-1111-1111-1111-111111111103', facilityName: 'Hyderabad Engineering Hub', zoneName: 'East Wing Gate', eventTime: '2026-12-09T18:10:00Z', badgeId: 'EMP-1188', eventType: 'ENTRY_DENIED', afterHours: false, doorHeldSeconds: 2.0, anomalyScore: 0.42, severity: 'MEDIUM', description: 'Expired contractor credential.', dataSource: 'SAMPLE_SYNTHETIC_IOT' },
];

export const SAMPLE_COST_REPORTS = [
  { id: 'c-1', facilityId: '11111111-1111-1111-1111-111111111101', facilityName: 'Infosys Innovation Tower A', reportPeriodStart: '2026-12-09', reportPeriodEnd: '2026-12-09', periodType: 'DAILY', electricityKwh: 4620.5, electricityCostUsd: 693.08, waterM3: 134.0, waterCostUsd: 288.10, maintenanceCostUsd: 410.00, operationalCostUsd: 520.00, totalCostUsd: 1911.18, projectedSavingsUsd: 215.40, tariffTier: 'BLENDED', dataSource: 'SAMPLE_SYNTHETIC_GENERATED' },
  { id: 'c-2', facilityId: '11111111-1111-1111-1111-111111111102', facilityName: 'Campus Core Data Center', reportPeriodStart: '2026-12-10', reportPeriodEnd: '2026-12-10', periodType: 'DAILY', electricityKwh: 2180.0, electricityCostUsd: 327.00, waterM3: 42.0, waterCostUsd: 90.30, maintenanceCostUsd: 350.00, operationalCostUsd: 410.00, totalCostUsd: 1177.30, projectedSavingsUsd: 96.50, tariffTier: 'MID_PEAK', dataSource: 'SAMPLE_SYNTHETIC_GENERATED' },
  { id: 'c-3', facilityId: '11111111-1111-1111-1111-111111111103', facilityName: 'Hyderabad Engineering Hub', reportPeriodStart: '2026-12-11', reportPeriodEnd: '2026-12-11', periodType: 'DAILY', electricityKwh: 3290.0, electricityCostUsd: 560.40, waterM3: 98.0, waterCostUsd: 210.70, maintenanceCostUsd: 680.00, operationalCostUsd: 490.00, totalCostUsd: 1941.10, projectedSavingsUsd: 274.00, tariffTier: 'ON_PEAK', dataSource: 'SAMPLE_SYNTHETIC_GENERATED' },
];

export const SAMPLE_ALERTS = [
  { id: 'a-1', facilityId: '11111111-1111-1111-1111-111111111101', facilityName: 'Infosys Innovation Tower A', sourceAgent: 'MAINTENANCE', severity: 'HIGH', status: 'OPEN', title: 'High Failure Risk on CHILLER-01', message: 'Vibration 7.4 mm/s and RUL 240h detected.', triggeredAt: '2026-12-11T10:20:00Z' },
  { id: 'a-2', facilityId: '11111111-1111-1111-1111-111111111102', facilityName: 'Campus Core Data Center', sourceAgent: 'SECURITY', severity: 'CRITICAL', status: 'OPEN', title: 'Door Forced Open in Server Hall A', message: 'After-hours forced entry event triggered security escalation.', triggeredAt: '2026-12-11T02:16:00Z' },
  { id: 'a-3', facilityId: '11111111-1111-1111-1111-111111111101', facilityName: 'Infosys Innovation Tower A', sourceAgent: 'ENERGY', severity: 'MEDIUM', status: 'ACKNOWLEDGED', title: 'Peak Load Spike in Central HVAC Plant', message: 'Consumption 246.9 kWh exceeded baseline.', triggeredAt: '2026-12-10T14:05:00Z' },
];

export const SAMPLE_RECOMMENDATIONS = [
  { id: 'rec-1', facilityId: '11111111-1111-1111-1111-111111111101', agentName: 'COST_AGENT', category: 'PEAK_SHAVING', priority: 'HIGH', status: 'PENDING', title: 'Pre-Cool Engineering Bay Off-Peak', recommendationText: 'Shift 18% chiller load to 04:00-06:00 off-peak window and schedule CHILLER-01 inspection.', estimatedSavingsUsd: 215.40, confidenceScore: 0.87 },
  { id: 'rec-2', facilityId: '11111111-1111-1111-1111-111111111103', agentName: 'OCCUPANCY_AGENT', category: 'HVAC_SETBACK', priority: 'MEDIUM', status: 'PENDING', title: 'Weekend HVAC Setback in Wing B', recommendationText: 'Occupancy below 18% on weekends; apply +2C setback.', estimatedSavingsUsd: 142.00, confidenceScore: 0.91 },
];

export const SAMPLE_AGENT_LOGS = [
  { id: 'log-1', facilityName: 'Infosys Innovation Tower A', agentName: 'INTELLIGENCE_ENGINE', executionStatus: 'COMPLETED', correlationId: 'smp-001', inputRecordsProcessed: 18, recommendationsGenerated: 2, alertsTriggered: 1, durationMs: 145, summary: 'Sample cross-agent cycle across Tower A.', executedAt: '2026-12-11T10:25:00Z' },
];

export const SAMPLE_USERS = [
  { id: 'u-1', username: 'admin', email: 'admin@facilityops.local', fullName: 'Platform Administrator', role: 'ADMIN', active: true },
  { id: 'u-2', username: 'manager', email: 'manager@facilityops.local', fullName: 'Facility Operations Manager', role: 'FACILITY_MANAGER', active: true },
  { id: 'u-3', username: 'viewer', email: 'viewer@facilityops.local', fullName: 'Operations Analyst Viewer', role: 'VIEWER', active: true },
];
