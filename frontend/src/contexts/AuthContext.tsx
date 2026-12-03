import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { setUnauthorizedHandler } from '../services/apiClient';
import { authService } from '../services/authService';
import type { AuthUser, LoginCredentials } from '../types/auth';

export type AuthStatus = 'loading' | 'authenticated' | 'unauthenticated' | 'error';

export interface AuthContextValue {
  status: AuthStatus;
  user: AuthUser | null;
  sessionNotice: string | null;
  sessionCheckError: string | null;
  login: (credentials: LoginCredentials) => Promise<AuthUser>;
  logout: () => Promise<void>;
  refreshSession: () => Promise<void>;
  clearSessionNotice: () => void;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [status, setStatus] = useState<AuthStatus>('loading');
  const [user, setUser] = useState<AuthUser | null>(null);
  const [sessionNotice, setSessionNotice] = useState<string | null>(null);
  const [sessionCheckError, setSessionCheckError] = useState<string | null>(null);

  const loadSession = useCallback(async (signal?: AbortSignal) => {
    setStatus('loading');
    setSessionCheckError(null);
    try {
      const currentUser = await authService.getCurrentUser(signal);
      if (signal?.aborted) {
        return;
      }
      if (currentUser) {
        setUser(currentUser);
        setStatus('authenticated');
        setSessionNotice(null);
      } else {
        setUser(null);
        setStatus('unauthenticated');
      }
    } catch (error) {
      if (signal?.aborted || (error instanceof Error && error.name === 'AbortError')) {
        return;
      }
      setUser(null);
      setStatus('error');
      setSessionCheckError(
        'Não foi possível verificar a sessão no servidor. Verifique a conexão e tente novamente.',
      );
    }
  }, []);

  useEffect(() => {
    const controller = new AbortController();
    void loadSession(controller.signal);
    return () => {
      controller.abort();
    };
  }, [loadSession]);

  useEffect(() => {
    setUnauthorizedHandler(() => {
      setUser(null);
      setStatus('unauthenticated');
      setSessionCheckError(null);
      setSessionNotice('Sua sessão expirou. Faça login novamente.');
    });
    return () => {
      setUnauthorizedHandler(null);
    };
  }, []);

  const login = useCallback(async (credentials: LoginCredentials) => {
    const authenticatedUser = await authService.login(credentials);
    setUser(authenticatedUser);
    setStatus('authenticated');
    setSessionNotice(null);
    setSessionCheckError(null);
    return authenticatedUser;
  }, []);

  const logout = useCallback(async () => {
    try {
      await authService.logout();
    } catch {
      // Mesmo se a sessão/CSRF já tiver expirado no servidor, o estado local deve ser encerrado.
    } finally {
      setUser(null);
      setStatus('unauthenticated');
      setSessionNotice(null);
      setSessionCheckError(null);
    }
  }, []);

  const refreshSession = useCallback(async () => {
    await loadSession();
  }, [loadSession]);

  const clearSessionNotice = useCallback(() => {
    setSessionNotice(null);
  }, []);

  const value = useMemo<AuthContextValue>(
    () => ({
      status,
      user,
      sessionNotice,
      sessionCheckError,
      login,
      logout,
      refreshSession,
      clearSessionNotice,
    }),
    [status, user, sessionNotice, sessionCheckError, login, logout, refreshSession, clearSessionNotice],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error('useAuth deve ser utilizado dentro de um AuthProvider.');
  }
  return context;
}
