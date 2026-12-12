import React from 'react';
import { Navigate } from 'react-router-dom';
import { ShieldX } from 'lucide-react';
import { useAuth } from '../../context/AuthContext';

export default function ProtectedRoute({ children, allowedRoles }) {
  const { user, hasRole } = useAuth();

  if (!user) {
    return <Navigate to="/login" replace />;
  }

  if (allowedRoles && allowedRoles.length > 0 && !hasRole(...allowedRoles)) {
    return (
      <div className="bg-slate-900 border border-red-500/30 rounded-2xl p-8 max-w-lg mx-auto mt-12 text-center">
        <ShieldX className="w-10 h-10 text-red-400 mx-auto mb-3" />
        <h2 className="text-lg font-bold text-white">Role Access Restricted</h2>
        <p className="text-sm text-slate-400 mt-2">
          Your current role (<span className="font-mono text-cyan-400">{user.role}</span>) does not have permission to view this page.
          Required role: <span className="font-mono text-amber-300">{allowedRoles.join(' or ')}</span>.
        </p>
      </div>
    );
  }

  return children;
}
