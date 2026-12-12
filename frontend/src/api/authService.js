import httpClient from './httpClient';

export const authService = {
  login: (username, password) => httpClient.post('/auth/login', { username, password }),
  register: (payload) => httpClient.post('/auth/register', payload),
  me: () => httpClient.get('/auth/me'),
  listUsers: (params) => httpClient.get('/users', { params }),
  updateUserRole: (id, role) => httpClient.patch(`/users/${id}/role`, null, { params: { role } }),
  toggleUserStatus: (id) => httpClient.patch(`/users/${id}/toggle-active`),
};
