import axios from 'axios';

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api/v1';

const httpClient = axios.create({
  baseURL: API_BASE_URL,
  timeout: 12000,
  headers: {
    'Content-Type': 'application/json',
  },
});

httpClient.interceptors.request.use((config) => {
  const token = localStorage.getItem('facilityops_token');
  if (token && token !== 'SAMPLE_PREVIEW_TOKEN') {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

httpClient.interceptors.response.use(
  (response) => response.data,
  (error) => {
    if (error.response?.status === 401) {
      localStorage.removeItem('facilityops_token');
      localStorage.removeItem('facilityops_user');
    }
    const serverMsg = error.response?.data?.message;
    const msg = serverMsg || (error.code === 'ERR_NETWORK' ? 'Backend API unreachable (network error).' : error.message);
    const wrapped = new Error(msg);
    wrapped.status = error.response?.status || 0;
    wrapped.isNetworkError = !error.response;
    return Promise.reject(wrapped);
  }
);

export { API_BASE_URL };
export default httpClient;
