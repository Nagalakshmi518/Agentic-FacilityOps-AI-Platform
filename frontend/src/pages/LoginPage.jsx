import React, { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Building2, Database, Lock, ShieldCheck } from 'lucide-react';
import { useAuth } from '../context/AuthContext';

export default function LoginPage() {
  const { login, enterSamplePreview } = useAuth();
  const navigate = useNavigate();
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [previewRole, setPreviewRole] = useState('ADMIN');
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');
    setLoading(true);
    try {
      await login(username, password);
      navigate('/');
    } catch (err) {
      setError(err.message || 'Authentication failed');
    } finally {
      setLoading(false);
    }
  };

  const handlePreview = () => {
    enterSamplePreview(previewRole);
    navigate('/');
  };

  return (
    <div className="min-h-screen flex items-center justify-center bg-slate-950 p-4">
      <div className="w-full max-w-md bg-slate-900 border border-slate-800 rounded-2xl p-8 shadow-2xl">
        <div className="flex items-center gap-3 mb-6">
          <div className="p-2.5 rounded-xl bg-cyan-500/15 border border-cyan-500/30">
            <Building2 className="w-7 h-7 text-cyan-400" />
          </div>
          <div>
            <h1 className="text-xl font-bold text-white">Agentic FacilityOps AI</h1>
            <p className="text-xs text-slate-400">Enterprise Building Operations &amp; Intelligence</p>
          </div>
        </div>

        {error && (
          <div className="mb-4 p-3 rounded-lg bg-red-500/15 border border-red-500/30 text-sm text-red-300">
            {error}
          </div>
        )}

        <form onSubmit={handleSubmit} className="space-y-4">
          <div>
            <label className="block text-xs font-medium text-slate-400 mb-1">Username</label>
            <input
              type="text"
              value={username}
              onChange={(e) => setUsername(e.target.value)}
              placeholder="e.g. admin"
              className="w-full px-3.5 py-2.5 rounded-lg bg-slate-950 border border-slate-800 text-slate-100 text-sm focus:outline-none focus:border-cyan-500"
              required
            />
          </div>
          <div>
            <label className="block text-xs font-medium text-slate-400 mb-1">Password</label>
            <input
              type="password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              placeholder="Enter your password"
              className="w-full px-3.5 py-2.5 rounded-lg bg-slate-950 border border-slate-800 text-slate-100 text-sm focus:outline-none focus:border-cyan-500"
              required
            />
          </div>
          <button
            type="submit"
            disabled={loading}
            className="w-full flex items-center justify-center gap-2 py-2.5 rounded-lg bg-cyan-500 hover:bg-cyan-400 disabled:opacity-50 text-slate-950 font-semibold text-sm transition-colors"
          >
            <Lock className="w-4 h-4" />
            {loading ? 'Authenticating...' : 'Sign In'}
          </button>
        </form>

        <div className="mt-6 pt-5 border-t border-slate-800">
          <div className="flex items-center gap-2 text-xs font-semibold text-amber-300 mb-2">
            <Database className="w-3.5 h-3.5" />
            Offline UI Preview (Clearly Labelled Sample Data)
          </div>
          <div className="flex items-center gap-2">
            <select
              value={previewRole}
              onChange={(e) => setPreviewRole(e.target.value)}
              className="flex-1 px-3 py-2 rounded-lg bg-slate-950 border border-slate-800 text-xs text-slate-200 focus:outline-none focus:border-amber-500"
            >
              <option value="ADMIN">ADMIN (Full Access)</option>
              <option value="FACILITY_MANAGER">FACILITY_MANAGER</option>
              <option value="VIEWER">VIEWER (Read-Only)</option>
            </select>
            <button
              type="button"
              onClick={handlePreview}
              className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-lg bg-amber-500/20 hover:bg-amber-500/30 text-amber-200 text-xs font-semibold border border-amber-500/30"
            >
              <ShieldCheck className="w-3.5 h-3.5" />
              Preview UI
            </button>
          </div>
        </div>
      </div>
    </div>
  );
}
