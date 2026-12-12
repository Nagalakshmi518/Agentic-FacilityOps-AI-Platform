import httpClient from './httpClient';

export const facilityService = {
  listFacilities: (params) => httpClient.get('/facilities', { params }),
  createFacility: (payload) => httpClient.post('/facilities', payload),
  updateFacility: (id, payload) => httpClient.put(`/facilities/${id}`, payload),
  listAssets: (params) => httpClient.get('/assets', { params }),
  createAsset: (payload) => httpClient.post('/assets', payload),
};
