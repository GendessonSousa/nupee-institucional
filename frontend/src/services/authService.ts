import { ApiError } from '../types/api';
import type { AuthUser, LoginCredentials } from '../types/auth';
import { apiRequest } from './apiClient';

export const authService = {
  async login(credentials: LoginCredentials): Promise<AuthUser> {
    return apiRequest<AuthUser>('/api/auth/login', {
      method: 'POST',
      body: {
        email: credentials.email.trim(),
        password: credentials.password,
      },
      skipUnauthorizedHandler: true,
    });
  },

  async getCurrentUser(signal?: AbortSignal): Promise<AuthUser | null> {
    try {
      return await apiRequest<AuthUser>('/api/auth/me', {
        method: 'GET',
        skipUnauthorizedHandler: true,
        signal,
      });
    } catch (error) {
      if (error instanceof ApiError && error.status === 401) {
        return null;
      }
      throw error;
    }
  },

  async logout(): Promise<void> {
    await apiRequest<void>('/api/auth/logout', {
      method: 'POST',
      skipUnauthorizedHandler: true,
    });
  },
};
