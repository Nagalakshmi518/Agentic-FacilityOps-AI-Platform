import httpClient from './httpClient';

export const operationsService = {
  listEnergyUsage: (params) => httpClient.get('/energy', { params }),
  createEnergyUsage: (payload) => httpClient.post('/energy', payload),
  analyzeLatestEnergy: (facilityId) => httpClient.post('/energy/analyze', null, { params: { facilityId } }),
  predictEnergyDemand: (payload) => httpClient.post('/energy/predict', payload),
  getEnergyAnomalies: (limit = 20) => httpClient.get('/energy/anomalies', { params: { limit } }),
  getEnergyRecommendations: (params) => httpClient.get('/energy/recommendations', { params }),
  getEnergyMetrics: () => httpClient.get('/energy/metrics'),
  getEnergyReport: (facilityId) => httpClient.get('/energy/report', { params: facilityId ? { facilityId } : {} }),

  listMaintenanceRecords: (params) => httpClient.get('/maintenance', { params }),
  createMaintenanceRecord: (payload) => httpClient.post('/maintenance', payload),
  getMaintenanceHealth: (facilityId) => httpClient.get('/maintenance/health', { params: facilityId ? { facilityId } : {} }),
  getMaintenanceRecommendations: (params) => httpClient.get('/maintenance/recommendations', { params }),
  getMaintenanceMetrics: () => httpClient.get('/maintenance/metrics'),
  listWorkOrders: (params) => httpClient.get('/work-orders', { params }),
  createWorkOrder: (payload) => httpClient.post('/work-orders', payload),
  updateWorkOrderStatus: (id, status) => httpClient.patch(`/work-orders/${id}/status`, null, { params: { status } }),

  listOccupancyRecords: (params) => httpClient.get('/occupancy', { params }),
  createOccupancyRecord: (payload) => httpClient.post('/occupancy', payload),

  listSecurityEvents: (params) => httpClient.get('/security', { params }),
  createSecurityEvent: (payload) => httpClient.post('/security', payload),

  listCostReports: (params) => httpClient.get('/cost', { params }),
  createCostReport: (payload) => httpClient.post('/cost', payload),
};
