import axios from 'axios';
import httpClient, { API_BASE_URL } from './httpClient';

function authHeaders() {
  const token = localStorage.getItem('facilityops_token');
  return token ? { Authorization: `Bearer ${token}` } : {};
}

function cleanParams(params = {}) {
  return Object.fromEntries(
    Object.entries(params).filter(([, value]) => value !== undefined && value !== null && value !== '')
  );
}

export const governanceService = {
  listAlerts: (params) => httpClient.get('/alerts', { params }),
  createAlert: (payload) => httpClient.post('/alerts', payload),
  acknowledgeAlert: (id) => httpClient.patch(`/alerts/${id}/acknowledge`),
  resolveAlert: (id) => httpClient.patch(`/alerts/${id}/resolve`),

  getFacilitySummaryReport: (params) => httpClient.get('/reports/facility-summary', { params: cleanParams(params) }),
  getDomainReport: (params) => httpClient.get('/reports/domain', { params: cleanParams(params) }),
  exportSummaryCsv: async (params = {}) => {
    const resp = await axios.get(`${API_BASE_URL}/reports/export/csv`, {
      params: cleanParams(params),
      headers: authHeaders(),
      responseType: 'blob',
    });
    return resp.data;
  },
  exportSummaryPdf: async (params = {}) => {
    const resp = await axios.get(`${API_BASE_URL}/reports/export/pdf`, {
      params: cleanParams(params),
      headers: authHeaders(),
      responseType: 'blob',
    });
    return resp.data;
  },

  orchestrateAgents: (facilityId) => httpClient.post('/intelligence/orchestrate', null, { params: facilityId ? { facilityId } : {} }),
  getIntelligenceStatus: (facilityId) => httpClient.get('/intelligence/status', { params: facilityId ? { facilityId } : {} }),
  getIntelligenceOverview: (facilityId) => httpClient.get('/intelligence/overview', { params: facilityId ? { facilityId } : {} }),
  listAgentLogs: (params) => httpClient.get('/agents/logs', { params }),
  listRecommendations: (params) => httpClient.get('/agents/recommendations', { params }),
  updateRecommendationStatus: (id, status) => httpClient.patch(`/agents/recommendations/${id}/status`, null, { params: { status } }),
};
