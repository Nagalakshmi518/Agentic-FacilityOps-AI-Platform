import React, { useState } from 'react';
import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import {
  Activity,
  BellRing,
  Building2,
  Cpu,
  DollarSign,
  FileBarChart,
  LayoutDashboard,
  LogOut,
  Menu,
  Settings,
  ShieldAlert,
  Users,
  Wrench,
  X,
  Zap,
} from 'lucide-react';
import { useAuth } from '../../context/AuthContext';

const NAV_ITEMS = [
  { to: '/', label: 'Facility Overview', icon: LayoutDashboard, roles: ['ADMIN', 'FACILITY_MANAGER', 'VIEWER'] },
  { to: '/intelligence', label: 'Intelligence Engine', icon: Cpu, roles: ['ADMIN', 'FACILITY_MANAGER', 'VIEWER'] },
  { to: '/energy', label: 'Energy Monitoring', icon: Zap, roles: ['ADMIN', 'FACILITY_MANAGER', 'VIEWER'] },
  { to: '/maintenance', label: 'Predictive Maintenance', icon: Wrench, roles: ['ADMIN', 'FACILITY_MANAGER', 'VIEWER'] },
  { to: '/occupancy', label: 'Occupancy Analytics', icon: Users, roles: ['ADMIN', 'FACILITY_MANAGER', 'VIEWER'] },
  { to: '/security', label: 'Security Monitoring', icon: ShieldAlert, roles: ['ADMIN', 'FACILITY_MANAGER', 'VIEWER'] },
  { to: '/cost', label: 'Cost Optimization', icon: DollarSign, roles: ['ADMIN', 'FACILITY_MANAGER', 'VIEWER'] },
  { to: '/alerts', label: 'Alerts & Notifications', icon: BellRing, roles: ['ADMIN', 'FACILITY_MANAGER', 'VIEWER'] },
  { to: '/reports', label: 'Reports & Analytics', icon: FileBarChart, roles: ['ADMIN', 'FACILITY_MANAGER', 'VIEWER'] },
  { to: '/settings', label: 'Settings & Users', icon: Settings, roles: ['ADMIN', 'FACILITY_MANAGER'] },
];

export default function DashboardLayout() {
  const { user, sampleMode, logout, hasRole } = useAuth();
  const navigate = useNavigate();
  const [mobileOpen, setMobileOpen] = useState(false);

  const visibleNav = NAV_ITEMS.filter((item) => hasRole(...item.roles));

  const handleLogout = () => {
    logout();
    navigate('/login');
  };

  const sidebarContent = (
    <>
      <div className="p-5 border-b border-slate-800 flex items-center justify-between">
        <div className="flex items-center gap-3">
          <div className="p-2 rounded-lg bg-cyan-500/15 border border-cyan-500/30">
            <Building2 className="w-6 h-6 text-cyan-400" />
          </div>
          <div>
            <div className="font-bold text-sm text-white">FacilityOps AI</div>
            <div className="text-[11px] text-slate-400">Enterprise Operations</div>
          </div>
        </div>
        <button
          type="button"
          onClick={() => setMobileOpen(false)}
          className="lg:hidden p-1.5 text-slate-400 hover:text-white"
          aria-label="Close navigation"
        >
          <X className="w-5 h-5" />
        </button>
      </div>

      <nav className="flex-1 p-3 space-y-1 overflow-y-auto">
        {visibleNav.map(({ to, label, icon: Icon }) => (
          <NavLink
            key={to}
            to={to}
            end={to === '/'}
            onClick={() => setMobileOpen(false)}
            className={({ isActive }) =>
              `flex items-center gap-3 px-3 py-2.5 rounded-lg text-sm font-medium transition-colors ${
                isActive
                  ? 'bg-cyan-500/15 text-cyan-300 border border-cyan-500/30'
                  : 'text-slate-400 hover:bg-slate-800/70 hover:text-slate-100'
              }`
            }
          >
            <Icon className="w-4 h-4 shrink-0" />
            <span>{label}</span>
          </NavLink>
        ))}
      </nav>

      <div className="p-4 border-t border-slate-800">
        <div className="flex items-center justify-between mb-3">
          <div className="min-w-0">
            <div className="text-sm font-semibold text-slate-200 truncate">{user?.fullName || user?.username}</div>
            <div className="flex items-center gap-1.5 mt-0.5">
              <span className="text-xs text-cyan-400 font-mono">{user?.role}</span>
              {sampleMode && (
                <span className="text-[10px] px-1.5 py-0.2 rounded bg-amber-500/20 text-amber-300 border border-amber-500/30">
                  PREVIEW
                </span>
              )}
            </div>
          </div>
          <Activity className="w-4 h-4 text-emerald-400 shrink-0" />
        </div>
        <button
          type="button"
          onClick={handleLogout}
          className="w-full flex items-center justify-center gap-2 px-3 py-2 rounded-lg bg-slate-800 hover:bg-slate-700 text-xs font-medium text-slate-200 transition-colors"
        >
          <LogOut className="w-4 h-4" />
          Sign Out
        </button>
      </div>
    </>
  );

  return (
    <div className="min-h-screen flex bg-slate-950 text-slate-100">
      {/* Desktop Sidebar */}
      <aside className="hidden lg:flex w-64 bg-slate-900 border-r border-slate-800 flex-col shrink-0">
        {sidebarContent}
      </aside>

      {/* Mobile Drawer */}
      {mobileOpen && (
        <div className="fixed inset-0 z-50 lg:hidden flex">
          <div className="fixed inset-0 bg-black/60" onClick={() => setMobileOpen(false)} />
          <aside className="relative w-64 bg-slate-900 border-r border-slate-800 flex flex-col z-10">
            {sidebarContent}
          </aside>
        </div>
      )}

      <div className="flex-1 flex flex-col min-w-0">
        {/* Mobile Top Header */}
        <header className="lg:hidden flex items-center justify-between px-4 py-3 bg-slate-900 border-b border-slate-800">
          <button
            type="button"
            onClick={() => setMobileOpen(true)}
            className="p-2 rounded-lg bg-slate-800 text-slate-200"
            aria-label="Open navigation"
          >
            <Menu className="w-5 h-5" />
          </button>
          <span className="font-bold text-sm text-white">Agentic FacilityOps AI</span>
          <span className="text-xs font-mono text-cyan-400">{user?.role}</span>
        </header>

        <main className="flex-1 overflow-y-auto p-4 sm:p-6 lg:p-8">
          <Outlet />
        </main>
      </div>
    </div>
  );
}
