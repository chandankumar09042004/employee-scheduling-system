import axios from 'axios';

const API_BASE_URL = import.meta.env.VITE_API_BASE_URL || '/api';

export const apiClient = axios.create({
  baseURL: API_BASE_URL,
  headers: { 'Content-Type': 'application/json' },
});

apiClient.interceptors.request.use((config) => {
  const token = sessionStorage.getItem('shiftflow_token');
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

apiClient.interceptors.response.use(
  (res) => res,
  (error) => {
    if (error.response?.status === 401) {
      const path = window.location.pathname;
      if (path !== '/login') {
        sessionStorage.removeItem('shiftflow_token');
        sessionStorage.removeItem('shiftflow_user');
        window.dispatchEvent(new CustomEvent('shiftflow:session-expired'));
      }
    }
    return Promise.reject(error);
  }
);

export function getErrorMessage(err, fallback = 'Operation failed') {
  return err?.response?.data?.message || err?.message || fallback;
}

export const authApi = {
  login: (data) => apiClient.post('/auth/login', data).then((r) => r.data),
  register: (data) => apiClient.post('/auth/register', data).then((r) => r.data),
  logout: () => apiClient.post('/auth/logout').then((r) => r.data),
  forgotPassword: (data) => apiClient.post('/auth/forgot-password', data).then((r) => r.data),
  resetPassword: (data) => apiClient.post('/auth/reset-password', data).then((r) => r.data),
  changePassword: (data) => apiClient.post('/auth/change-password', data).then((r) => r.data),
  me: () => apiClient.get('/auth/me').then((r) => r.data),
};

export const departmentApi = {
  listPublic: () => apiClient.get('/departments/public').then((r) => r.data),
  list: () => apiClient.get('/departments').then((r) => r.data),
  create: (data) => apiClient.post('/departments', data).then((r) => r.data),
  update: (id, data) => apiClient.put(`/departments/${id}`, data).then((r) => r.data),
  remove: (id) => apiClient.delete(`/departments/${id}`),
};

export const employeeApi = {
  search: (params) => apiClient.get('/employees', { params }).then((r) => r.data),
  me: () => apiClient.get('/employees/me').then((r) => r.data),
  updateMe: (data) => apiClient.put('/employees/me', data).then((r) => r.data),
  colleagues: () => apiClient.get('/employees/colleagues').then((r) => r.data),
  designations: () => apiClient.get('/employees/designations').then((r) => r.data),
  get: (id) => apiClient.get(`/employees/${id}`).then((r) => r.data),
  stats: (id) => apiClient.get(`/employees/${id}/stats`).then((r) => r.data),
  create: (data) => apiClient.post('/employees', data).then((r) => r.data),
  update: (id, data) => apiClient.put(`/employees/${id}`, data).then((r) => r.data),
  deactivate: (id) => apiClient.delete(`/employees/${id}`),
};

export const shiftApi = {
  list: (params) => apiClient.get('/shifts', { params }).then((r) => r.data),
  get: (id) => apiClient.get(`/shifts/${id}`).then((r) => r.data),
  create: (data) => apiClient.post('/shifts', data).then((r) => r.data),
  update: (id, data) => apiClient.put(`/shifts/${id}`, data).then((r) => r.data),
  remove: (id) => apiClient.delete(`/shifts/${id}`),
  checkConflict: (id, employeeId) =>
    apiClient.get(`/shifts/${id}/check-conflict`, { params: { employeeId } }).then((r) => r.data),
  assign: (id, data) => apiClient.post(`/shifts/${id}/assign`, data).then((r) => r.data),
  unassign: (assignmentId) => apiClient.delete(`/shifts/assignments/${assignmentId}`),
};

export const schedulingApi = {
  generate: (data) => apiClient.post('/scheduling/generate', data).then((r) => r.data),
  periods: () => apiClient.get('/scheduling/periods').then((r) => r.data),
  getPeriod: (id) => apiClient.get(`/scheduling/periods/${id}`).then((r) => r.data),
  approvePeriod: (id, comments) =>
    apiClient.post(`/scheduling/periods/${id}/approve`, { comments }).then((r) => r.data),
  publishPeriod: (id, comments) =>
    apiClient.post(`/scheduling/periods/${id}/publish`, { comments }).then((r) => r.data),
  roster: (params) => apiClient.get('/scheduling/roster', { params }).then((r) => r.data),
};

export const leaveApi = {
  apply: (data) => apiClient.post('/leaves', data).then((r) => r.data),
  my: () => apiClient.get('/leaves/my').then((r) => r.data),
  balances: (year) => apiClient.get('/leaves/balances', { params: { year } }).then((r) => r.data),
  calendar: (params) => apiClient.get('/leaves/calendar', { params }).then((r) => r.data),
  list: (status) => apiClient.get('/leaves', { params: status ? { status } : {} }).then((r) => r.data),
  approve: (id, comment) => apiClient.put(`/leaves/${id}/approve`, { comment }).then((r) => r.data),
  reject: (id, comment) => apiClient.put(`/leaves/${id}/reject`, { comment }).then((r) => r.data),
  cancel: (id) => apiClient.put(`/leaves/${id}/cancel`).then((r) => r.data),
};

export const swapApi = {
  create: (data) => apiClient.post('/shift-swaps', data).then((r) => r.data),
  list: (status) => apiClient.get('/shift-swaps', { params: status ? { status } : {} }).then((r) => r.data),
  approve: (id, comment) => apiClient.put(`/shift-swaps/${id}/approve`, { comment }).then((r) => r.data),
  reject: (id, comment) => apiClient.put(`/shift-swaps/${id}/reject`, { comment }).then((r) => r.data),
};

export const attendanceApi = {
  checkIn: (data) => apiClient.post('/attendance/check-in', data).then((r) => r.data),
  checkOut: (data) => apiClient.post('/attendance/check-out', data).then((r) => r.data),
  my: (params) => apiClient.get('/attendance/my', { params }).then((r) => r.data),
  report: (params) => apiClient.get('/attendance/report', { params }).then((r) => r.data),
};

export const dashboardApi = {
  admin: (departmentId) =>
    apiClient.get('/dashboard/admin', { params: departmentId ? { departmentId } : {} }).then((r) => r.data),
  employee: () => apiClient.get('/dashboard/employee').then((r) => r.data),
};

export const notificationApi = {
  list: () => apiClient.get('/notifications').then((r) => r.data),
  unreadCount: () => apiClient.get('/notifications/unread-count').then((r) => r.data),
  markRead: (id) => apiClient.put(`/notifications/${id}/read`).then((r) => r.data),
  markAllRead: () => apiClient.put('/notifications/read-all').then((r) => r.data),
};

export const rulesApi = {
  list: () => apiClient.get('/rules').then((r) => r.data),
  effective: (departmentId) =>
    apiClient.get('/rules/effective', { params: departmentId ? { departmentId } : {} }).then((r) => r.data),
  upsert: (data) => apiClient.put('/rules', data).then((r) => r.data),
};
