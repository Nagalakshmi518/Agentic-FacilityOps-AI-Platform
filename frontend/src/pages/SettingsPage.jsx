import React, { useCallback, useEffect, useState } from 'react';
import { Building2, Plus, Settings, UserPlus } from 'lucide-react';
import { authService } from '../api/authService';
import { facilityService } from '../api/facilityService';
import { governanceService } from '../api/governanceService';
import { SAMPLE_AGENT_LOGS, SAMPLE_FACILITIES, SAMPLE_USERS } from '../api/sampleData';
import { StatusBadge } from '../components/common/Badges';
import DataTable from '../components/common/DataTable';
import { ErrorBanner, LoadingSpinner, PageHeader, SampleDataBanner } from '../components/common/StateFeedback';
import { useAuth } from '../context/AuthContext';
import { extractItems } from '../hooks/dataUtils';

export default function SettingsPage() {
  const { sampleMode, setSampleMode, hasRole } = useAuth();
  const isAdmin = hasRole('ADMIN');

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [users, setUsers] = useState([]);
  const [facilities, setFacilities] = useState([]);
  const [agentLogs, setAgentLogs] = useState([]);
  const [userPage, setUserPage] = useState(0);

  const [showUserForm, setShowUserForm] = useState(false);
  const [userForm, setUserForm] = useState({ username: '', email: '', fullName: '', password: '', role: 'VIEWER' });

  const [showFacForm, setShowFacForm] = useState(false);
  const [facForm, setFacForm] = useState({ code: '', name: '', facilityType: 'OFFICE_TOWER', city: '', address: '', totalAreaSqft: '60000', floors: '4', maxOccupancy: '300' });

  const loadSample = useCallback(() => {
    setSampleMode(true);
    setUsers(SAMPLE_USERS);
    setFacilities(SAMPLE_FACILITIES);
    setAgentLogs(SAMPLE_AGENT_LOGS);
    setError('');
  }, [setSampleMode]);

  const loadData = useCallback(async () => {
    if (sampleMode) {
      loadSample();
      setLoading(false);
      return;
    }
    setLoading(true);
    setError('');
    try {
      const requests = [
        facilityService.listFacilities({ page: 0, size: 100 }),
        governanceService.listAgentLogs({ page: 0, size: 50 }),
      ];
      if (isAdmin) {
        requests.push(authService.listUsers({ page: 0, size: 100 }));
      }
      const [fRes, lRes, uRes] = await Promise.all(requests);
      setFacilities(extractItems(fRes));
      setAgentLogs(extractItems(lRes));
      if (uRes) setUsers(extractItems(uRes));
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [sampleMode, isAdmin, loadSample]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const handleCreateUser = async (e) => {
    e.preventDefault();
    try {
      if (sampleMode) {
        setUsers((prev) => [{ id: `u-${Date.now()}`, ...userForm, active: true }, ...prev]);
      } else {
        await authService.register(userForm);
        await loadData();
      }
      setShowUserForm(false);
      setUserForm({ username: '', email: '', fullName: '', password: '', role: 'VIEWER' });
    } catch (err) {
      setError(err.message);
    }
  };

  const handleToggleUser = async (id) => {
    try {
      if (sampleMode) {
        setUsers((prev) => prev.map((u) => (u.id === id ? { ...u, active: !u.active } : u)));
      } else {
        await authService.toggleUserStatus(id);
        await loadData();
      }
    } catch (err) {
      setError(err.message);
    }
  };

  const handleCreateFacility = async (e) => {
    e.preventDefault();
    const payload = {
      ...facForm,
      totalAreaSqft: Number(facForm.totalAreaSqft),
      floors: Number(facForm.floors),
      maxOccupancy: Number(facForm.maxOccupancy),
      status: 'ACTIVE',
    };
    try {
      if (sampleMode) {
        setFacilities((prev) => [{ id: `f-${Date.now()}`, ...payload }, ...prev]);
      } else {
        await facilityService.createFacility(payload);
        await loadData();
      }
      setShowFacForm(false);
      setFacForm({ code: '', name: '', facilityType: 'OFFICE_TOWER', city: '', address: '', totalAreaSqft: '60000', floors: '4', maxOccupancy: '300' });
    } catch (err) {
      setError(err.message);
    }
  };

  const userColumns = [
    { key: 'username', label: 'Username', render: (u) => <span className="font-semibold text-white">{u.username}</span> },
    { key: 'fullName', label: 'Full Name' },
    { key: 'email', label: 'Email' },
    { key: 'role', label: 'Role', render: (u) => <span className="font-mono text-xs text-cyan-300">{u.role}</span> },
    { key: 'active', label: 'State', render: (u) => <StatusBadge status={u.active ? 'ACTIVE' : 'INACTIVE'} /> },
    {
      key: 'actions',
      label: 'Actions',
      render: (u) => (
        <button type="button" onClick={() => handleToggleUser(u.id)} className="px-2.5 py-1 rounded bg-slate-800 hover:bg-slate-700 text-xs text-slate-200 border border-slate-700">
          {u.active ? 'Disable' : 'Enable'}
        </button>
      ),
    },
  ];

  return (
    <div>
      <PageHeader
        title="Settings & User Management"
        subtitle="Role-based user administration (ADMIN), facility onboarding, and agent execution audit"
        action={
          <div className="flex gap-2">
            <button
              type="button"
              onClick={() => setShowFacForm((v) => !v)}
              className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-lg bg-slate-800 hover:bg-slate-700 text-xs font-medium text-slate-100 border border-slate-700"
            >
              <Plus className="w-3.5 h-3.5" />
              Add Facility
            </button>
            {isAdmin && (
              <button
                type="button"
                onClick={() => setShowUserForm((v) => !v)}
                className="inline-flex items-center gap-1.5 px-4 py-2 rounded-lg bg-cyan-500 hover:bg-cyan-400 text-slate-950 text-xs font-semibold"
              >
                <UserPlus className="w-3.5 h-3.5" />
                Create User
              </button>
            )}
          </div>
        }
      />

      <SampleDataBanner visible={sampleMode} />
      <ErrorBanner message={error} onRetry={loadData} onEnableSample={loadSample} />

      {showUserForm && isAdmin && (
        <form onSubmit={handleCreateUser} className="bg-slate-900 border border-cyan-500/30 rounded-xl p-5 mb-6 grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
          <input value={userForm.username} onChange={(e) => setUserForm({ ...userForm, username: e.target.value })} placeholder="Username" className="px-3 py-2 rounded-lg bg-slate-950 border border-slate-800 text-sm text-slate-100" required />
          <input value={userForm.fullName} onChange={(e) => setUserForm({ ...userForm, fullName: e.target.value })} placeholder="Full Name" className="px-3 py-2 rounded-lg bg-slate-950 border border-slate-800 text-sm text-slate-100" required />
          <input type="email" value={userForm.email} onChange={(e) => setUserForm({ ...userForm, email: e.target.value })} placeholder="Email" className="px-3 py-2 rounded-lg bg-slate-950 border border-slate-800 text-sm text-slate-100" required />
          <input type="password" value={userForm.password} onChange={(e) => setUserForm({ ...userForm, password: e.target.value })} placeholder="Password (min 8 chars)" minLength={8} className="px-3 py-2 rounded-lg bg-slate-950 border border-slate-800 text-sm text-slate-100" required />
          <select value={userForm.role} onChange={(e) => setUserForm({ ...userForm, role: e.target.value })} className="px-3 py-2 rounded-lg bg-slate-950 border border-slate-800 text-sm text-slate-100">
            <option value="ADMIN">ADMIN</option>
            <option value="FACILITY_MANAGER">FACILITY_MANAGER</option>
            <option value="VIEWER">VIEWER</option>
          </select>
          <div className="flex gap-2">
            <button type="submit" className="px-4 py-2 rounded-lg bg-cyan-500 text-slate-950 text-xs font-semibold">Save User</button>
            <button type="button" onClick={() => setShowUserForm(false)} className="px-4 py-2 rounded-lg bg-slate-800 text-slate-300 text-xs">Cancel</button>
          </div>
        </form>
      )}

      {showFacForm && (
        <form onSubmit={handleCreateFacility} className="bg-slate-900 border border-slate-700 rounded-xl p-5 mb-6 grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
          <input value={facForm.code} onChange={(e) => setFacForm({ ...facForm, code: e.target.value })} placeholder="Code (e.g. TOWER-B)" className="px-3 py-2 rounded-lg bg-slate-950 border border-slate-800 text-sm text-slate-100" required />
          <input value={facForm.name} onChange={(e) => setFacForm({ ...facForm, name: e.target.value })} placeholder="Facility Name" className="px-3 py-2 rounded-lg bg-slate-950 border border-slate-800 text-sm text-slate-100" required />
          <input value={facForm.city} onChange={(e) => setFacForm({ ...facForm, city: e.target.value })} placeholder="City" className="px-3 py-2 rounded-lg bg-slate-950 border border-slate-800 text-sm text-slate-100" required />
          <input value={facForm.address} onChange={(e) => setFacForm({ ...facForm, address: e.target.value })} placeholder="Address" className="px-3 py-2 rounded-lg bg-slate-950 border border-slate-800 text-sm text-slate-100" required />
          <div className="sm:col-span-2 lg:col-span-4 flex gap-2">
            <button type="submit" className="px-4 py-2 rounded-lg bg-cyan-500 text-slate-950 text-xs font-semibold">Save Facility</button>
            <button type="button" onClick={() => setShowFacForm(false)} className="px-4 py-2 rounded-lg bg-slate-800 text-slate-300 text-xs">Cancel</button>
          </div>
        </form>
      )}

      {loading ? (
        <LoadingSpinner />
      ) : (
        <div className="space-y-6">
          {isAdmin && (
            <div>
              <h2 className="text-sm font-semibold text-slate-200 mb-3 flex items-center gap-2">
                <Settings className="w-4 h-4 text-cyan-400" />
                User Accounts &amp; Roles
              </h2>
              <DataTable columns={userColumns} rows={users} page={userPage} pageSize={5} onPageChange={setUserPage} />
            </div>
          )}

          <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
            <div className="bg-slate-900 border border-slate-800 rounded-xl p-5">
              <h2 className="text-sm font-semibold text-slate-200 mb-3 flex items-center gap-2">
                <Building2 className="w-4 h-4 text-cyan-400" />
                Registered Facilities
              </h2>
              <div className="space-y-2.5">
                {facilities.map((f) => (
                  <div key={f.id} className="p-3 rounded-lg bg-slate-950 border border-slate-800 flex items-center justify-between">
                    <div>
                      <div className="text-sm font-medium text-white">{f.name} <span className="font-mono text-xs text-cyan-400">({f.code})</span></div>
                      <div className="text-xs text-slate-400">{f.city} • {f.floors} floors • {f.totalAreaSqft} sqft</div>
                    </div>
                    <StatusBadge status={f.status} />
                  </div>
                ))}
              </div>
            </div>

            <div className="bg-slate-900 border border-slate-800 rounded-xl p-5">
              <h2 className="text-sm font-semibold text-slate-200 mb-3">Recent Agent Execution Logs</h2>
              <div className="space-y-2.5">
                {agentLogs.map((l) => (
                  <div key={l.id} className="p-3 rounded-lg bg-slate-950 border border-slate-800">
                    <div className="flex items-center justify-between mb-1">
                      <span className="font-mono text-xs text-cyan-400">{l.agentName}</span>
                      <StatusBadge status={l.executionStatus} />
                    </div>
                    <div className="text-xs text-slate-300">{l.summary}</div>
                  </div>
                ))}
              </div>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
