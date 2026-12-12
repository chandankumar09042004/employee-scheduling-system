import React, { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { authApi } from '../api/client';
import { useToast } from './ToastContext';

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const { showToast } = useToast();
  const [token, setToken] = useState(() => localStorage.getItem('shiftflow_token'));
  const [user, setUser] = useState(() => {
    const raw = localStorage.getItem('shiftflow_user');
    try {
      return raw ? JSON.parse(raw) : null;
    } catch {
      return null;
    }
  });
  const [loading, setLoading] = useState(Boolean(token));
  const [liveTick, setLiveTick] = useState(0);

  const clearSession = useCallback(() => {
    localStorage.removeItem('shiftflow_token');
    localStorage.removeItem('shiftflow_user');
    setToken(null);
    setUser(null);
  }, []);

  useEffect(() => {
    const onExpired = () => {
      clearSession();
      showToast('Your session expired. Please sign in again.', 'warning', 'Session Expired');
    };
    window.addEventListener('shiftflow:session-expired', onExpired);
    return () => window.removeEventListener('shiftflow:session-expired', onExpired);
  }, [clearSession, showToast]);

  useEffect(() => {
    if (!token) {
      setLoading(false);
      return;
    }
    authApi
      .me()
      .then((profile) => {
        setUser(profile);
        localStorage.setItem('shiftflow_user', JSON.stringify(profile));
      })
      .catch((err) => {
        // Keep persistent 1-year session alive across cold-starts/network blips; only clear on 401/403
        if (err?.response?.status === 401 || err?.response?.status === 403) {
          clearSession();
        }
      })
      .finally(() => setLoading(false));
  }, [token, clearSession]);

  // Real-time SSE subscription for live notifications & automatic schedule refreshes
  useEffect(() => {
    if (!token) return;
    const base = import.meta.env.VITE_API_BASE_URL || '/api';
    const url = `${base}/events/stream?token=${encodeURIComponent(token)}`;
    const es = new EventSource(url);

    es.addEventListener('notification', (ev) => {
      try {
        const data = JSON.parse(ev.data);
        showToast(data.message, 'info', data.title);
      } catch {
        // ignore malformed event
      }
      setLiveTick((t) => t + 1);
    });

    const handleScheduleChange = () => {
      setLiveTick((t) => t + 1);
    };
    es.addEventListener('schedule_updated', handleScheduleChange);
    es.addEventListener('schedule_published', handleScheduleChange);

    return () => es.close();
  }, [token, showToast]);

  const login = async (email, password) => {
    const res = await authApi.login({ email, password });
    localStorage.setItem('shiftflow_token', res.accessToken);
    localStorage.setItem('shiftflow_user', JSON.stringify(res.user));
    setToken(res.accessToken);
    setUser(res.user);
    return res.user;
  };

  // Registration does NOT log in automatically; user must sign in explicitly afterwards
  const register = async (payload) => {
    return authApi.register(payload);
  };

  const logout = async () => {
    try {
      await authApi.logout();
    } catch {
      // stateless JWT
    }
    clearSession();
  };

  return (
    <AuthContext.Provider value={{ token, user, loading, liveTick, login, register, logout }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  return useContext(AuthContext);
}
