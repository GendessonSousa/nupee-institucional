import { act, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { appRoutes } from './App';
import { AuthProvider } from './contexts/AuthContext';
import { resetApiClientState } from './services/apiClient';
import { toUpdateInstitutionalPayload } from './services/institutionalAdminService';
import { INSTITUTIONAL_TEST_FIXTURE } from './test/fixtures/institutionalFixture';

function renderAt(initialEntries: string | string[]) {
  const entries = Array.isArray(initialEntries) ? initialEntries : [initialEntries];
  const router = createMemoryRouter(appRoutes, {
    initialEntries: entries,
    initialIndex: entries.length - 1,
  });

  const view = render(
    <AuthProvider>
      <RouterProvider router={router} />
    </AuthProvider>,
  );

  return { router, ...view };
}

describe('App authentication and routing integration', () => {
  beforeEach(() => {
    resetApiClientState();
    document.cookie = 'XSRF-TOKEN=csrf-router';
    vi.restoreAllMocks();
  });

  it('keeps public landing page accessible without authentication', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = String(input);
      if (url === '/api/auth/me') {
        return new Response(
          JSON.stringify({ status: 401, message: 'Autenticação necessária.', fieldErrors: [] }),
          { status: 401 },
        );
      }
      if (url === '/api/public/institutional') {
        return new Response(JSON.stringify(INSTITUTIONAL_TEST_FIXTURE), { status: 200 });
      }
      if (url === '/api/public/team') {
        return new Response(JSON.stringify([]), { status: 200 });
      }
      return new Response(null, { status: 404 });
    });

    renderAt('/');

    expect(
      await screen.findByRole('heading', { name: /Ciência, pesquisa e formação em Endodontia/i }),
    ).toBeInTheDocument();
  });

  it('redirects unauthenticated /admin/* navigation to /login and returns to requested route after login', async () => {
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = String(input);
      if (url === '/api/auth/me') {
        return new Response(
          JSON.stringify({ status: 401, message: 'Autenticação necessária.', fieldErrors: [] }),
          { status: 401 },
        );
      }
      if (url === '/api/auth/login') {
        return new Response(
          JSON.stringify({ id: '1', name: 'Admin NUPEE', email: 'admin@nupee.edu.br' }),
          { status: 200 },
        );
      }
      if (url === '/api/admin/institutional') {
        return new Response(
          JSON.stringify({ ...INSTITUTIONAL_TEST_FIXTURE, updatedAt: '2026-12-02T14:00:00Z' }),
          { status: 200 },
        );
      }
      return new Response(null, { status: 404 });
    });

    const user = userEvent.setup();
    renderAt('/admin/institucional');

    await waitFor(() => {
      expect(screen.getByRole('heading', { name: 'Acesso restrito' })).toBeInTheDocument();
    });

    await user.type(screen.getByLabelText(/E-mail/i), 'admin@nupee.edu.br');
    await user.type(screen.getByLabelText(/Senha/i), 'senhafortenupee');
    await user.click(screen.getByRole('button', { name: 'Entrar no painel' }));

    await waitFor(() => {
      expect(screen.getByRole('heading', { name: 'Informações Institucionais' })).toBeInTheDocument();
    });
    expect(screen.getByText('Admin NUPEE')).toBeInTheDocument();
    expect(await screen.findByLabelText(/Sobretítulo de abertura/i)).toHaveValue(
      INSTITUTIONAL_TEST_FIXTURE.heroEyebrow,
    );
    expect(fetchSpy).toHaveBeenCalledWith('/api/auth/login', expect.objectContaining({ method: 'POST' }));
  });

  it('validates login fields and shows clear error message on invalid credentials', async () => {
    vi.spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ status: 401, message: 'Autenticação necessária.', fieldErrors: [] }), {
          status: 401,
        }),
      )
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ status: 401, message: 'Credenciais inválidas.', fieldErrors: [] }), {
          status: 401,
        }),
      );

    const user = userEvent.setup();
    renderAt('/login');

    await waitFor(() => {
      expect(screen.getByRole('heading', { name: 'Acesso restrito' })).toBeInTheDocument();
    });

    await user.click(screen.getByRole('button', { name: 'Entrar no painel' }));
    expect(screen.getByText('Informe o e-mail administrativo.')).toBeInTheDocument();
    expect(screen.getByText('Informe a senha.')).toBeInTheDocument();

    await user.type(screen.getByLabelText(/E-mail/i), 'admin@nupee.edu.br');
    await user.type(screen.getByLabelText(/Senha/i), 'senhaerrada123');
    await user.click(screen.getByRole('button', { name: 'Entrar no painel' }));

    await waitFor(() => {
      expect(screen.getByRole('alert')).toHaveTextContent('Credenciais inválidas.');
    });
    expect(screen.queryByText('Sua sessão expirou. Faça login novamente.')).not.toBeInTheDocument();
  });

  it('prevents an already authenticated user from staying on /login', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = String(input);
      if (url === '/api/auth/me') {
        return new Response(
          JSON.stringify({ id: '1', name: 'Admin NUPEE', email: 'admin@nupee.edu.br' }),
          { status: 200 },
        );
      }
      if (url === '/api/admin/institutional') {
        return new Response(JSON.stringify(INSTITUTIONAL_TEST_FIXTURE), { status: 200 });
      }
      return new Response(null, { status: 404 });
    });

    renderAt('/login');

    await waitFor(() => {
      expect(screen.getByRole('heading', { name: 'Informações Institucionais' })).toBeInTheDocument();
    });
  });

  it('redirects to /login with expiration message on unexpected 401 and maps update payload cleanly', async () => {
    const fetchSpy = vi.spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ id: '1', name: 'Admin NUPEE', email: 'admin@nupee.edu.br' }), {
          status: 200,
        }),
      )
      .mockResolvedValueOnce(
        new Response(JSON.stringify(INSTITUTIONAL_TEST_FIXTURE), { status: 200 }),
      )
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ status: 401, message: 'Autenticação necessária.', fieldErrors: [] }), {
          status: 401,
        }),
      );

    const user = userEvent.setup();
    renderAt('/admin/institucional');

    await waitFor(() => {
      expect(screen.getByLabelText(/Sobretítulo de abertura/i)).toBeInTheDocument();
    });

    await user.type(screen.getByLabelText(/Sobretítulo de abertura/i), ' editado');
    await user.click(screen.getByRole('button', { name: 'Salvar alterações' }));

    await waitFor(() => {
      expect(screen.getByRole('heading', { name: 'Acesso restrito' })).toBeInTheDocument();
    });
    expect(screen.getByText('Sua sessão expirou. Faça login novamente.')).toBeInTheDocument();

    const putBody = JSON.parse(String(fetchSpy.mock.calls[2]![1]?.body)) as Record<string, unknown>;
    expect(putBody.pillars).toBeUndefined();
    expect(putBody.updatedAt).toBeUndefined();
    expect(putBody.teachingDescription).toBe(
      toUpdateInstitutionalPayload(INSTITUTIONAL_TEST_FIXTURE).teachingDescription,
    );
  });

  it('executes logout request, clears state, and redirects to /login', async () => {
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = String(input);
      if (url === '/api/auth/me') {
        return new Response(
          JSON.stringify({ id: '1', name: 'Admin NUPEE', email: 'admin@nupee.edu.br' }),
          { status: 200 },
        );
      }
      if (url === '/api/admin/institutional') {
        return new Response(JSON.stringify(INSTITUTIONAL_TEST_FIXTURE), { status: 200 });
      }
      if (url === '/api/auth/logout') {
        return new Response(null, { status: 204 });
      }
      return new Response(null, { status: 404 });
    });

    const user = userEvent.setup();
    renderAt('/admin/institucional');

    await waitFor(() => {
      expect(screen.getByRole('button', { name: 'Sair' })).toBeInTheDocument();
    });
    await user.click(screen.getByRole('button', { name: 'Sair' }));

    await waitFor(() => {
      expect(screen.getByRole('heading', { name: 'Acesso restrito' })).toBeInTheDocument();
    });
    expect(fetchSpy).toHaveBeenCalledWith('/api/auth/logout', expect.objectContaining({ method: 'POST' }));
  });

  it('redirects to /login with expiration notice on unexpected 401 when loading institutional data', async () => {
    vi.spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ id: '1', name: 'Admin NUPEE', email: 'admin@nupee.edu.br' }), {
          status: 200,
        }),
      )
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ status: 401, message: 'Autenticação necessária.', fieldErrors: [] }), {
          status: 401,
        }),
      );

    renderAt('/admin/institucional');

    await waitFor(() => {
      expect(screen.getByRole('heading', { name: 'Acesso restrito' })).toBeInTheDocument();
    });
    expect(screen.getByText('Sua sessão expirou. Faça login novamente.')).toBeInTheDocument();
  });

  it('allows internal navigation without confirmation when there are no pending edits', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = String(input);
      if (url === '/api/auth/me') {
        return new Response(
          JSON.stringify({ id: '1', name: 'Admin NUPEE', email: 'admin@nupee.edu.br' }),
          { status: 200 },
        );
      }
      if (url === '/api/admin/institutional') {
        return new Response(JSON.stringify(INSTITUTIONAL_TEST_FIXTURE), { status: 200 });
      }
      if (url === '/api/public/institutional') {
        return new Response(JSON.stringify(INSTITUTIONAL_TEST_FIXTURE), { status: 200 });
      }
      if (url === '/api/public/team') {
        return new Response(JSON.stringify([]), { status: 200 });
      }
      return new Response(null, { status: 404 });
    });

    const user = userEvent.setup();
    renderAt('/admin/institucional');

    await waitFor(() => {
      expect(screen.getByLabelText(/Sobretítulo de abertura/i)).toBeInTheDocument();
    });

    await user.click(screen.getByRole('link', { name: 'Ver site público' }));

    await waitFor(() => {
      expect(
        screen.getByRole('heading', { name: /Ciência, pesquisa e formação em Endodontia/i }),
      ).toBeInTheDocument();
    });
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('asks confirmation before leaving dirty form via public link or browser history and respects user choice', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = String(input);
      if (url === '/api/auth/me') {
        return new Response(
          JSON.stringify({ id: '1', name: 'Admin NUPEE', email: 'admin@nupee.edu.br' }),
          { status: 200 },
        );
      }
      if (url === '/api/admin/institutional') {
        return new Response(JSON.stringify(INSTITUTIONAL_TEST_FIXTURE), { status: 200 });
      }
      if (url === '/api/public/institutional') {
        return new Response(JSON.stringify(INSTITUTIONAL_TEST_FIXTURE), { status: 200 });
      }
      if (url === '/api/public/team') {
        return new Response(JSON.stringify([]), { status: 200 });
      }
      return new Response(null, { status: 404 });
    });

    const user = userEvent.setup();
    const { router } = renderAt(['/', '/admin/institucional']);

    const eyebrowInput = await screen.findByLabelText(/Sobretítulo de abertura/i);
    await user.clear(eyebrowInput);
    await user.type(eyebrowInput, 'NUPEE • Editado sem salvar');

    // Tentativa pelo link "Ver site público" -> cancelar mantém o formulário intacto
    await user.click(screen.getByRole('link', { name: 'Ver site público' }));
    expect(screen.getByRole('dialog', { name: 'Descartar alterações não salvas?' })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Continuar editando' }));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(screen.getByLabelText(/Sobretítulo de abertura/i)).toHaveValue('NUPEE • Editado sem salvar');

    // Tentativa pelo histórico do navegador -> confirmar permite sair para '/'
    await act(async () => {
      await router.navigate(-1);
    });
    expect(screen.getByRole('dialog', { name: 'Descartar alterações não salvas?' })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Sair sem salvar' }));
    await waitFor(() => {
      expect(
        screen.getByRole('heading', { name: /Ciência, pesquisa e formação em Endodontia/i }),
      ).toBeInTheDocument();
    });
  });

  it('protects /admin/equipe route and navigates cleanly between institutional and team panels', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = String(input);
      if (url === '/api/auth/me') {
        return new Response(
          JSON.stringify({ status: 401, message: 'Autenticação necessária.', fieldErrors: [] }),
          { status: 401 },
        );
      }
      if (url === '/api/auth/login') {
        return new Response(
          JSON.stringify({ id: '1', name: 'Admin NUPEE', email: 'admin@nupee.edu.br' }),
          { status: 200 },
        );
      }
      if (url === '/api/admin/team') {
        return new Response(JSON.stringify([]), { status: 200 });
      }
      if (url === '/api/admin/institutional') {
        return new Response(JSON.stringify(INSTITUTIONAL_TEST_FIXTURE), { status: 200 });
      }
      return new Response(null, { status: 404 });
    });

    const user = userEvent.setup();
    renderAt('/admin/equipe');

    await waitFor(() => {
      expect(screen.getByRole('heading', { name: 'Acesso restrito' })).toBeInTheDocument();
    });

    await user.type(screen.getByLabelText(/E-mail/i), 'admin@nupee.edu.br');
    await user.type(screen.getByLabelText(/Senha/i), 'senhafortenupee');
    await user.click(screen.getByRole('button', { name: 'Entrar no painel' }));

    await waitFor(() => {
      expect(screen.getByRole('heading', { name: 'Equipe do NUPEE' })).toBeInTheDocument();
    });
    expect(await screen.findByText('Nenhum integrante cadastrado até o momento.')).toBeInTheDocument();

    await user.click(screen.getByRole('link', { name: 'Informações Institucionais' }));
    await waitFor(() => {
      expect(screen.getByRole('heading', { name: 'Informações Institucionais' })).toBeInTheDocument();
    });

    await user.click(screen.getByRole('link', { name: 'Equipe' }));
    await waitFor(() => {
      expect(screen.getByRole('heading', { name: 'Equipe do NUPEE' })).toBeInTheDocument();
    });
  });
});
