import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from 'react';
import { useQueryClient } from '@tanstack/react-query';
import {
  apiRequest,
  refreshAccessTokenSingleFlight,
  registerSessionExpiredHandler,
} from '@/api/client';
import type { AuthTokenResponse, RoleName, UserSummary } from '@/api/types';
import { setAccessToken } from './tokenStore';

interface AuthContextValue {
  user: UserSummary | null;
  isLoading: boolean;
  login: (email: string, password: string) => Promise<void>;
  register: (fullName: string, email: string, password: string) => Promise<void>;
  changePassword: (currentPassword: string, newPassword: string) => Promise<void>;
  logout: () => Promise<void>;
  hasAnyRole: (...roles: RoleName[]) => boolean;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const queryClient = useQueryClient();
  const [user, setUser] = useState<UserSummary | null>(null);
  const [isLoading, setIsLoading] = useState(true);

  const clearSession = useCallback(() => {
    setAccessToken(null);
    setUser(null);
    queryClient.clear();
  }, [queryClient]);

  useEffect(() => {
    registerSessionExpiredHandler(clearSession);
    return () => registerSessionExpiredHandler(null);
  }, [clearSession]);

  // Silent session bootstrap on page reload using the HttpOnly refresh cookie.
  useEffect(() => {
    let active = true;
    (async () => {
      try {
        const token = await refreshAccessTokenSingleFlight();
        if (!token || !active) {
          return;
        }
        const me = await apiRequest<UserSummary>('/api/v1/auth/me', { skipAuthRefresh: true });
        if (active) {
          setUser(me);
        }
      } catch {
        if (active) {
          setAccessToken(null);
          setUser(null);
        }
      } finally {
        if (active) {
          setIsLoading(false);
        }
      }
    })();
    return () => {
      active = false;
    };
  }, []);

  const login = useCallback(async (email: string, password: string) => {
    const data = await apiRequest<AuthTokenResponse>('/api/v1/auth/login', {
      method: 'POST',
      body: { email, password },
      skipAuthRefresh: true,
    });
    setAccessToken(data.accessToken);
    setUser(data.user);
  }, []);

  const register = useCallback(async (fullName: string, email: string, password: string) => {
    const data = await apiRequest<AuthTokenResponse>('/api/v1/auth/register', {
      method: 'POST',
      body: { fullName, email, password },
      skipAuthRefresh: true,
    });
    setAccessToken(data.accessToken);
    setUser(data.user);
  }, []);

  const changePassword = useCallback(async (currentPassword: string, newPassword: string) => {
    const data = await apiRequest<AuthTokenResponse>('/api/v1/auth/change-password', {
      method: 'POST',
      body: { currentPassword, newPassword },
    });
    setAccessToken(data.accessToken);
    setUser(data.user);
  }, []);

  const logout = useCallback(async () => {
    try {
      await apiRequest<void>('/api/v1/auth/logout', {
        method: 'POST',
        skipAuthRefresh: true,
      });
    } finally {
      clearSession();
    }
  }, [clearSession]);

  const hasAnyRole = useCallback(
    (...roles: RoleName[]) => Boolean(user?.roles.some((r) => roles.includes(r))),
    [user],
  );

  const value = useMemo(
    () => ({ user, isLoading, login, register, changePassword, logout, hasAnyRole }),
    [user, isLoading, login, register, changePassword, logout, hasAnyRole],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used within AuthProvider');
  return ctx;
}
