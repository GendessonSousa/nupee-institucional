import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthProvider, useAuth } from '../AuthContext';
import { apiRequest, resetApiClientState } from '../../services/apiClient';

function AuthProbe() {
  const { status, user, sessionNotice, sessionCheckError, login, logout, refreshSession } = useAuth();

  return (
    <div>
      <span data-testid="status">{status}</span>
      <span data-testid="user">{user ? `${user.name} (${user.email})` : 'none'}</span>
      <span data-testid="notice">{sessionNotice ?? 'none'}</span>
      <span data-testid="error">{sessionCheckError ?? 'none'}</span>
      <button onClick={() => void login({ email: 'admin@nupee.edu.br', password: 'senhafortenupee' })}>
        Login
      </button>
      <button onClick={() => void logout()}>Logout</button>
      <button onClick={() => void refreshSession()}>Refresh</button>
      <button onClick={() => void apiRequest('/api/admin/institutional').catch(() => {})}>
        Protected401
      </button>
    </div>
  );
}

describe('AuthContext', () => {
  beforeEach(() => {
    resetApiClientState();
    document.cookie = 'XSRF-TOKEN=csrf-teste';
    vi.restoreAllMocks();
  });

  it('recovers authenticated session from /api/auth/me on startup', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      new Response(JSON.stringify({ id: '1', name: 'Coordenação', email: 'coord@nupee.edu.br' }), {
        status: 200,
      }),
    );

    render(
      <AuthProvider>
        <AuthProbe />
      </AuthProvider>,
    );

    await waitFor(() => {
      expect(screen.getByTestId('status')).toHaveTextContent('authenticated');
    });
    expect(screen.getByTestId('user')).toHaveTextContent('Coordenação (coord@nupee.edu.br)');
    expect(screen.getByTestId('notice')).toHaveTextContent('none');
  });

  it('treats /api/auth/me 401 as unauthenticated without session-expired notice', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      new Response(JSON.stringify({ status: 401, message: 'Autenticação necessária.', fieldErrors: [] }), {
        status: 401,
      }),
    );

    render(
      <AuthProvider>
        <AuthProbe />
      </AuthProvider>,
    );

    await waitFor(() => {
      expect(screen.getByTestId('status')).toHaveTextContent('unauthenticated');
    });
    expect(screen.getByTestId('notice')).toHaveTextContent('none');
    expect(screen.getByTestId('error')).toHaveTextContent('none');
  });

  it('does not treat 5xx on /api/auth/me as expired session and allows retry', async () => {
    vi.spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ status: 503, message: 'Indisponível', fieldErrors: [] }), {
          status: 503,
        }),
      )
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ id: '1', name: 'Admin', email: 'admin@nupee.edu.br' }), {
          status: 200,
        }),
      );

    const user = userEvent.setup();
    render(
      <AuthProvider>
        <AuthProbe />
      </AuthProvider>,
    );

    await waitFor(() => {
      expect(screen.getByTestId('status')).toHaveTextContent('error');
    });
    expect(screen.getByTestId('notice')).toHaveTextContent('none');
    expect(screen.getByTestId('error')).not.toHaveTextContent('none');

    await user.click(screen.getByRole('button', { name: 'Refresh' }));
    await waitFor(() => {
      expect(screen.getByTestId('status')).toHaveTextContent('authenticated');
    });
  });

  it('does not treat network failures (TypeError) on /api/auth/me as expired session and allows retry', async () => {
    vi.spyOn(globalThis, 'fetch')
      .mockRejectedValueOnce(new TypeError('Failed to fetch'))
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ id: '1', name: 'Admin', email: 'admin@nupee.edu.br' }), {
          status: 200,
        }),
      );

    const user = userEvent.setup();
    render(
      <AuthProvider>
        <AuthProbe />
      </AuthProvider>,
    );

    await waitFor(() => {
      expect(screen.getByTestId('status')).toHaveTextContent('error');
    });
    expect(screen.getByTestId('notice')).toHaveTextContent('none');
    expect(screen.getByTestId('error')).not.toHaveTextContent('none');

    await user.click(screen.getByRole('button', { name: 'Refresh' }));
    await waitFor(() => {
      expect(screen.getByTestId('status')).toHaveTextContent('authenticated');
    });
  });

  it('clears authenticated session on unexpected 401 and also clears state on logout failure', async () => {
    vi.spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ id: '1', name: 'Admin', email: 'admin@nupee.edu.br' }), {
          status: 200,
        }),
      )
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ status: 401, message: 'Autenticação necessária.', fieldErrors: [] }), {
          status: 401,
        }),
      )
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ id: '1', name: 'Admin', email: 'admin@nupee.edu.br' }), {
          status: 200,
        }),
      )
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ status: 403, message: 'CSRF expirado', fieldErrors: [] }), {
          status: 403,
        }),
      );

    const user = userEvent.setup();
    render(
      <AuthProvider>
        <AuthProbe />
      </AuthProvider>,
    );

    await waitFor(() => {
      expect(screen.getByTestId('status')).toHaveTextContent('authenticated');
    });

    await user.click(screen.getByRole('button', { name: 'Protected401' }));
    await waitFor(() => {
      expect(screen.getByTestId('status')).toHaveTextContent('unauthenticated');
    });
    expect(screen.getByTestId('notice')).toHaveTextContent('Sua sessão expirou. Faça login novamente.');

    await user.click(screen.getByRole('button', { name: 'Login' }));
    await waitFor(() => {
      expect(screen.getByTestId('status')).toHaveTextContent('authenticated');
    });

    await user.click(screen.getByRole('button', { name: 'Logout' }));
    await waitFor(() => {
      expect(screen.getByTestId('status')).toHaveTextContent('unauthenticated');
    });
    expect(screen.getByTestId('user')).toHaveTextContent('none');
  });
});
