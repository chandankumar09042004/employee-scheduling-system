import React from 'react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { AuthProvider } from './context/AuthContext';
import { ThemeProvider } from './context/ThemeContext';
import { ToastProvider } from './context/ToastContext';
import ProtectedRoute from './components/ProtectedRoute';
import Layout from './components/Layout';
import LoginPage from './pages/LoginPage';
import DashboardPage from './pages/DashboardPage';
import EmployeesPage from './pages/EmployeesPage';
import ShiftsAndRosterPage from './pages/ShiftsAndRosterPage';
import AiSchedulerPage from './pages/AiSchedulerPage';
import LeavesPage from './pages/LeavesPage';
import ShiftSwapsPage from './pages/ShiftSwapsPage';
import AttendancePage from './pages/AttendancePage';
import AdminSettingsPage from './pages/AdminSettingsPage';
import ProfilePage from './pages/ProfilePage';
import NotificationsPage from './pages/NotificationsPage';

export function AppRoutes() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route
        path="/"
        element={
          <ProtectedRoute>
            <Layout />
          </ProtectedRoute>
        }
      >
        <Route index element={<Navigate to="/dashboard" replace />} />
        <Route path="dashboard" element={<DashboardPage />} />
        <Route path="roster" element={<ShiftsAndRosterPage />} />
        <Route
          path="ai-scheduler"
          element={
            <ProtectedRoute roles={['ADMIN', 'MANAGER']}>
              <AiSchedulerPage />
            </ProtectedRoute>
          }
        />
        <Route
          path="employees"
          element={
            <ProtectedRoute roles={['ADMIN', 'MANAGER']}>
              <EmployeesPage />
            </ProtectedRoute>
          }
        />
        <Route path="leaves" element={<LeavesPage />} />
        <Route path="swaps" element={<ShiftSwapsPage />} />
        <Route path="attendance" element={<AttendancePage />} />
        <Route
          path="settings"
          element={
            <ProtectedRoute roles={['ADMIN', 'MANAGER']}>
              <AdminSettingsPage />
            </ProtectedRoute>
          }
        />
        <Route path="notifications" element={<NotificationsPage />} />
        <Route path="profile" element={<ProfilePage />} />
      </Route>
      <Route path="*" element={<Navigate to="/dashboard" replace />} />
    </Routes>
  );
}

export default function App() {
  return (
    <ThemeProvider>
      <ToastProvider>
        <AuthProvider>
          <BrowserRouter>
            <AppRoutes />
          </BrowserRouter>
        </AuthProvider>
      </ToastProvider>
    </ThemeProvider>
  );
}
