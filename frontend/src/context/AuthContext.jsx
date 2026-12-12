import React, { createContext, useContext, useState } from 'react';
import { authService } from '../api/authService';

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [user, setUser] = useState(() => {
    try {
      const raw = localStorage.getItem('facilityops_user');
      return raw ? JSON.parse(raw) : null;
    } catch {
      return null;
    }
  });

  const [sampleMode, setSampleMode] = useState(
    () => localStorage.getItem('facilityops_sample_mode') === 'true'
  );

  const login = async (username, password) => {
    const res = await authService.login(username, password);
    const { accessToken, user: userProfile } = res.data;
    localStorage.setItem('facilityops_token', accessToken);
    localStorage.setItem('facilityops_user', JSON.stringify(userProfile));
    localStorage.setItem('facilityops_sample_mode', 'false');
    setSampleMode(false);
    setUser(userProfile);
    return userProfile;
  };

  const enterSamplePreview = (role = 'ADMIN') => {
    const previewUser = {
      id: 'sample-preview-user',
      username: role.toLowerCase() + '_preview',
      email: `${role.toLowerCase()}@preview.local`,
      fullName: `${role.replace('_', ' ')} (Sample Preview)`,
      role,
    };
    localStorage.setItem('facilityops_token', 'SAMPLE_PREVIEW_TOKEN');
    localStorage.setItem('facilityops_user', JSON.stringify(previewUser));
    localStorage.setItem('facilityops_sample_mode', 'true');
    setSampleMode(true);
    setUser(previewUser);
    return previewUser;
  };

  const logout = () => {
    localStorage.removeItem('facilityops_token');
    localStorage.removeItem('facilityops_user');
    localStorage.removeItem('facilityops_sample_mode');
    setSampleMode(false);
    setUser(null);
  };

  const hasRole = (...roles) => {
    if (!user?.role) return false;
    return roles.includes(user.role);
  };

  return (
    <AuthContext.Provider value={{ user, sampleMode, setSampleMode, login, enterSamplePreview, logout, hasRole }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  return useContext(AuthContext);
}
