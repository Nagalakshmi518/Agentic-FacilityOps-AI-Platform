import React from 'react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import DashboardLayout from './components/layout/DashboardLayout';
import ProtectedRoute from './components/layout/ProtectedRoute';
import { AuthProvider } from './context/AuthContext';
import AlertsPage from './pages/AlertsPage';
import CostOptimizationPage from './pages/CostOptimizationPage';
import EnergyPage from './pages/EnergyPage';
import IntelligenceDashboardPage from './pages/IntelligenceDashboardPage';
import LoginPage from './pages/LoginPage';
import MainDashboardPage from './pages/MainDashboardPage';
import MaintenancePage from './pages/MaintenancePage';
import OccupancyPage from './pages/OccupancyPage';
import ReportsPage from './pages/ReportsPage';
import SecurityPage from './pages/SecurityPage';
import SettingsPage from './pages/SettingsPage';

export default function App() {
  return (
    <AuthProvider>
      <BrowserRouter>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route
            path="/"
            element={
              <ProtectedRoute>
                <DashboardLayout />
              </ProtectedRoute>
            }
          >
            <Route index element={<MainDashboardPage />} />
            <Route path="intelligence" element={<IntelligenceDashboardPage />} />
            <Route path="energy" element={<EnergyPage />} />
            <Route path="maintenance" element={<MaintenancePage />} />
            <Route path="occupancy" element={<OccupancyPage />} />
            <Route path="security" element={<SecurityPage />} />
            <Route path="cost" element={<CostOptimizationPage />} />
            <Route path="alerts" element={<AlertsPage />} />
            <Route path="reports" element={<ReportsPage />} />
            <Route
              path="settings"
              element={
                <ProtectedRoute allowedRoles={['ADMIN', 'FACILITY_MANAGER']}>
                  <SettingsPage />
                </ProtectedRoute>
              }
            />
          </Route>
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  );
}
