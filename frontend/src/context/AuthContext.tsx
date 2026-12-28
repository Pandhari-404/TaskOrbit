import React, { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { api, TOKEN_KEYS, unwrap } from '../api/client';
import { AuthResponse, UserProfile } from '../types';

interface AuthContextValue {
  user: UserProfile | null;
  loading: boolean;
  isAuthenticated: boolean;
  hasRole: (role: string) => boolean;
  homeRoute: () => string;
  login: (email: string, password: string) => Promise<UserProfile>;
  registerCompany: (payload: Record<string, unknown>) => Promise<UserProfile>;
  logout: () => Promise<void>;
  refreshProfile: () => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [user, setUser] = useState<UserProfile | null>(null);
  const [loading, setLoading] = useState(true);

  const persistAuth = (data: AuthResponse) => {
    localStorage.setItem(TOKEN_KEYS.access, data.accessToken);
    localStorage.setItem(TOKEN_KEYS.refresh, data.refreshToken);
    setUser(data.user);
    return data.user;
  };

  const refreshProfile = useCallback(async () => {
    const token = localStorage.getItem(TOKEN_KEYS.access);
    if (!token) {
      setUser(null);
      setLoading(false);
      return;
    }
    try {
      const profile = await unwrap<UserProfile>(api.get('/auth/me'));
      setUser(profile);
    } catch {
      localStorage.removeItem(TOKEN_KEYS.access);
      localStorage.removeItem(TOKEN_KEYS.refresh);
      setUser(null);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    refreshProfile();
  }, [refreshProfile]);

  const login = async (email: string, password: string) => {
    const data = await unwrap<AuthResponse>(api.post('/auth/login', { email, password }));
    return persistAuth(data);
  };

  const registerCompany = async (payload: Record<string, unknown>) => {
    const data = await unwrap<AuthResponse>(api.post('/auth/register-company', payload));
    return persistAuth(data);
  };

  const logout = async () => {
    const refreshToken = localStorage.getItem(TOKEN_KEYS.refresh);
    try {
      await api.post('/auth/logout', { refreshToken });
    } catch {
      // ignore network error on logout
    }
    localStorage.removeItem(TOKEN_KEYS.access);
    localStorage.removeItem(TOKEN_KEYS.refresh);
    setUser(null);
  };

  const hasRole = useCallback((role: string) => Boolean(user?.roles?.includes(role)), [user]);

  const homeRoute = useCallback(() => {
    if (!user) return '/login';
    if (user.roles.includes('SUPER_ADMIN')) return '/platform';
    if (user.roles.includes('TECHNICIAN') && !user.roles.includes('ADMIN') && !user.roles.includes('COMPANY_OWNER')) {
      return '/tech';
    }
    if (user.roles.includes('CUSTOMER') && !user.roles.includes('ADMIN') && !user.roles.includes('COMPANY_OWNER')) {
      return '/portal';
    }
    if (user.company && !user.company.onboardingCompleted && user.roles.includes('COMPANY_OWNER')) {
      return '/onboarding';
    }
    return '/dashboard';
  }, [user]);

  return (
    <AuthContext.Provider
      value={{
        user,
        loading,
        isAuthenticated: Boolean(user),
        hasRole,
        homeRoute,
        login,
        registerCompany,
        logout,
        refreshProfile,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
};

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used within AuthProvider');
  return ctx;
}
