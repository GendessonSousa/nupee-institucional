import { act, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { appRoutes } from './App';
import { AuthProvider } from './contexts/AuthContext';
import { resetApiClientState } from './services/apiClient';
import { toUpdateInstitutionalPayload } from './services/institutionalAdminService';
import { INSTITUTIONAL_TEST_FIXTURE } from './test/fixtures/institutionalFixture';
import type { InstitutionalInfo } from './types/institutional';
import type { TeamMember, UpdateTeamMemberPayload } from './types/team';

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

    // Tentativa pelo link "Ver site público" -> foco inicial, trap Tab/Shift+Tab, Escape e restauração de foco
    const publicLink = screen.getByRole('link', { name: 'Ver site público' });
    publicLink.focus();
    expect(publicLink).toHaveFocus();

    await user.click(publicLink);
    const discardDialog = screen.getByRole('dialog', { name: 'Descartar alterações não salvas?' });
    expect(discardDialog).toBeInTheDocument();
    expect(within(discardDialog).getByRole('heading', { level: 2, name: 'Descartar alterações não salvas?' })).toBeInTheDocument();

    const continueBtn = within(discardDialog).getByRole('button', { name: 'Continuar editando' });
    const leaveBtn = within(discardDialog).getByRole('button', { name: 'Sair sem salvar' });
    expect(continueBtn).toHaveFocus();

    await user.tab();
    expect(leaveBtn).toHaveFocus();

    await user.tab();
    expect(continueBtn).toHaveFocus();

    await user.tab({ shift: true });
    expect(leaveBtn).toHaveFocus();

    await user.keyboard('{Escape}');
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(publicLink).toHaveFocus();

    // Confirmação via botão mantém o formulário intacto após clique
    await user.click(publicLink);
    const secondDialog = screen.getByRole('dialog', { name: 'Descartar alterações não salvas?' });
    await user.click(within(secondDialog).getByRole('button', { name: 'Continuar editando' }));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(screen.getByLabelText(/Sobretítulo de abertura/i)).toHaveValue('NUPEE • Editado sem salvar');

    // Skip-link administrativo aponta para <main id="admin-main-content" tabIndex={-1}>
    const adminSkipLink = screen.getByRole('link', { name: 'Pular para o conteúdo principal' });
    expect(adminSkipLink).toHaveAttribute('href', '#admin-main-content');
    const adminMain = screen.getByRole('main');
    expect(adminMain).toHaveAttribute('id', 'admin-main-content');
    expect(adminMain).toHaveAttribute('tabindex', '-1');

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

  it('completes end-to-end admin workflow (login with field errors -> institutional -> team CRUD/photo/reorder/status -> public landing page)', async () => {
    let authenticated = false;
    let institutionalState: InstitutionalInfo = structuredClone({
      ...INSTITUTIONAL_TEST_FIXTURE,
      updatedAt: '2026-12-02T12:00:00Z',
    });
    let membersState: TeamMember[] = [
      {
        id: '1',
        name: 'Profa. Dra. Helena',
        category: 'FACULTY',
        isCoordinator: true,
        role: 'Coordenadora',
        bio: 'Coordenação científica.',
        photoUrl: null,
        links: null,
        active: true,
        displayOrder: 0,
      },
      {
        id: '2',
        name: 'Lucas Andrade',
        category: 'STUDENT',
        isCoordinator: false,
        role: 'Pesquisador discente',
        bio: null,
        photoUrl: null,
        links: null,
        active: true,
        displayOrder: 0,
      },
    ];
    let nextId = 3;

    const sortMembers = (list: TeamMember[]) =>
      [...list].sort(
        (a, b) =>
          Number(Boolean(b.isCoordinator)) - Number(Boolean(a.isCoordinator)) ||
          a.displayOrder - b.displayOrder ||
          a.name.localeCompare(b.name, 'pt-BR'),
      );

    vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:e2e-photo-preview');
    vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => {});

    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      const url = String(input);
      const method = init?.method ?? 'GET';

      if (url === '/api/auth/me' && method === 'GET') {
        if (!authenticated) {
          return new Response(
            JSON.stringify({ status: 401, message: 'Autenticação necessária.', fieldErrors: [] }),
            { status: 401 },
          );
        }
        return new Response(
          JSON.stringify({ id: '1', name: 'Admin NUPEE', email: 'admin@nupee.edu.br' }),
          { status: 200 },
        );
      }

      if (url === '/api/auth/login' && method === 'POST') {
        const payload = JSON.parse(String(init?.body)) as { email: string; password: string };
        if (payload.email === 'invalido@nupee.edu.br') {
          return new Response(
            JSON.stringify({
              status: 400,
              message: 'Erro de validação nos dados enviados.',
              fieldErrors: [{ field: 'email', message: 'E-mail não reconhecido pelo servidor.' }],
            }),
            { status: 400 },
          );
        }
        authenticated = true;
        return new Response(
          JSON.stringify({ id: '1', name: 'Admin NUPEE', email: payload.email }),
          { status: 200 },
        );
      }

      if (url === '/api/admin/institutional' && method === 'GET') {
        return new Response(JSON.stringify(institutionalState), { status: 200 });
      }

      if (url === '/api/admin/institutional' && method === 'PUT') {
        const body = JSON.parse(String(init?.body)) as Record<string, unknown>;
        institutionalState = {
          ...institutionalState,
          heroEyebrow: String(body.heroEyebrow),
          updatedAt: '2026-12-03T00:10:00Z',
        };
        return new Response(JSON.stringify(institutionalState), { status: 200 });
      }

      if (url === '/api/admin/team' && method === 'GET') {
        return new Response(JSON.stringify(sortMembers(membersState)), { status: 200 });
      }

      if (url === '/api/admin/team' && method === 'POST') {
        const body = JSON.parse(String(init?.body)) as UpdateTeamMemberPayload;
        const created: TeamMember = {
          id: String(nextId++),
          name: body.name,
          category: body.category,
          isCoordinator: body.isCoordinator,
          role: body.role,
          bio: body.bio,
          photoUrl: null,
          links: body.lattesUrl ? { lattesUrl: body.lattesUrl } : null,
          active: body.active,
          displayOrder: body.displayOrder,
        };
        membersState = [...membersState, created];
        return new Response(JSON.stringify(created), { status: 201 });
      }

      const updateMatch = url.match(/^\/api\/admin\/team\/(\d+)$/);
      if (updateMatch && method === 'PUT') {
        const targetId = updateMatch[1]!;
        const body = JSON.parse(String(init?.body)) as UpdateTeamMemberPayload;
        membersState = membersState.map((member) =>
          member.id === targetId
            ? {
                ...member,
                name: body.name,
                category: body.category,
                isCoordinator: body.isCoordinator,
                role: body.role,
                bio: body.bio,
                links: body.lattesUrl ? { lattesUrl: body.lattesUrl } : null,
                active: body.active,
                displayOrder: body.displayOrder,
              }
            : member,
        );
        return new Response(JSON.stringify(membersState.find((m) => m.id === targetId)), { status: 200 });
      }

      const photoMatch = url.match(/^\/api\/admin\/team\/(\d+)\/photo$/);
      if (photoMatch && method === 'POST') {
        const targetId = photoMatch[1]!;
        membersState = membersState.map((member) =>
          member.id === targetId
            ? { ...member, photoUrl: `/api/public/media/team/member-${targetId}.jpg` }
            : member,
        );
        return new Response(JSON.stringify(membersState.find((m) => m.id === targetId)), { status: 200 });
      }

      if (url === '/api/admin/team/reorder' && method === 'PATCH') {
        const body = JSON.parse(String(init?.body)) as {
          items: Array<{ id: number; displayOrder: number }>;
        };
        const orderMap = new Map(body.items.map((item) => [String(item.id), item.displayOrder]));
        membersState = membersState.map((member) =>
          orderMap.has(member.id) ? { ...member, displayOrder: orderMap.get(member.id)! } : member,
        );
        return new Response(JSON.stringify(sortMembers(membersState)), { status: 200 });
      }

      const statusMatch = url.match(/^\/api\/admin\/team\/(\d+)\/status$/);
      if (statusMatch && method === 'PATCH') {
        const targetId = statusMatch[1]!;
        const body = JSON.parse(String(init?.body)) as { active: boolean };
        membersState = membersState.map((member) =>
          member.id === targetId ? { ...member, active: body.active } : member,
        );
        return new Response(JSON.stringify(membersState.find((m) => m.id === targetId)), { status: 200 });
      }

      if (url === '/api/public/institutional' && method === 'GET') {
        return new Response(JSON.stringify(institutionalState), { status: 200 });
      }

      if (url === '/api/public/team' && method === 'GET') {
        return new Response(
          JSON.stringify(sortMembers(membersState).filter((member) => member.active)),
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

    // Backend 400 fieldErrors no LoginPage
    const emailInput = screen.getByLabelText(/E-mail/i);
    const passwordInput = screen.getByLabelText(/Senha/i);
    await user.type(emailInput, 'invalido@nupee.edu.br');
    await user.type(passwordInput, 'senhatemporaria');
    await user.click(screen.getByRole('button', { name: 'Entrar no painel' }));

    expect(await screen.findByText('E-mail não reconhecido pelo servidor.')).toBeInTheDocument();
    expect(emailInput).toHaveAttribute('aria-invalid', 'true');

    // Login válido
    await user.clear(emailInput);
    await user.type(emailInput, 'admin@nupee.edu.br');
    await user.click(screen.getByRole('button', { name: 'Entrar no painel' }));

    // Edição institucional
    const eyebrowInput = await screen.findByLabelText(/Sobretítulo de abertura/i);
    await user.clear(eyebrowInput);
    await user.type(eyebrowInput, 'NUPEE • Endodontia Integrada');
    await user.click(screen.getByRole('button', { name: 'Salvar alterações' }));
    expect(
      await screen.findByText('Informações institucionais atualizadas com sucesso.'),
    ).toBeInTheDocument();

    // Navega para Equipe
    await user.click(screen.getByRole('link', { name: 'Equipe' }));
    expect(await screen.findByText('Lucas Andrade')).toBeInTheDocument();

    // Cria novo integrante com foto
    await user.click(screen.getByRole('button', { name: 'Novo integrante' }));
    await user.type(screen.getByLabelText(/Nome completo/i), 'Mariana Costa');
    await user.selectOptions(screen.getByLabelText(/Categoria/i), 'STUDENT');
    await user.type(screen.getByLabelText(/Cargo ou atuação/i), 'Iniciação Científica');
    const photoFile = new File(['jpegbytes'], 'mariana.jpg', { type: 'image/jpeg' });
    await user.upload(screen.getByLabelText(/Fotografia individual/i), photoFile);
    await user.click(screen.getByRole('button', { name: 'Cadastrar integrante' }));

    expect(
      await screen.findByText('Fotografia de "Mariana Costa" atualizada com sucesso.'),
    ).toBeInTheDocument();

    // Edita integrante existente
    const regularRegion = screen.getByRole('region', { name: 'Docentes e discentes pesquisadores' });
    const lucasArticle = within(regularRegion).getByText('Lucas Andrade').closest('li')!;
    await user.click(within(lucasArticle).getByRole('button', { name: 'Editar' }));
    const memberNameInput = screen.getByLabelText(/Nome completo/i);
    await user.clear(memberNameInput);
    await user.type(memberNameInput, 'Lucas Andrade Silva');
    await user.click(screen.getByRole('button', { name: 'Salvar alterações' }));
    expect(
      await screen.findByText('Dados de "Lucas Andrade Silva" atualizados com sucesso.'),
    ).toBeInTheDocument();

    // Reordena Mariana Costa para o topo do grupo
    await user.click(
      within(regularRegion).getByRole('button', { name: 'Subir Mariana Costa na ordem' }),
    );
    expect(
      await screen.findByText('Ordem de exibição da equipe atualizada com sucesso.'),
    ).toBeInTheDocument();

    // Desativa e reativa Mariana, depois desativa Lucas Andrade Silva para validar filtro na landing
    const marianaItem = within(regularRegion).getByText('Mariana Costa').closest('li')!;
    await user.click(within(marianaItem).getByRole('button', { name: 'Desativar integrante' }));
    await user.click(screen.getByRole('button', { name: 'Confirmar desativação' }));
    expect(
      await screen.findByText('Integrante "Mariana Costa" desativado com sucesso.'),
    ).toBeInTheDocument();

    const marianaInactiveItem = within(regularRegion).getByText('Mariana Costa').closest('li')!;
    await user.click(within(marianaInactiveItem).getByRole('button', { name: 'Ativar integrante' }));
    expect(
      await screen.findByText('Integrante "Mariana Costa" ativado com sucesso.'),
    ).toBeInTheDocument();

    const lucasUpdatedItem = within(regularRegion).getByText('Lucas Andrade Silva').closest('li')!;
    await user.click(within(lucasUpdatedItem).getByRole('button', { name: 'Desativar integrante' }));
    await user.click(screen.getByRole('button', { name: 'Confirmar desativação' }));
    expect(
      await screen.findByText('Integrante "Lucas Andrade Silva" desativado com sucesso.'),
    ).toBeInTheDocument();

    // Conferência na landing page pública
    await user.click(screen.getByRole('link', { name: 'Ver site público' }));
    expect(await screen.findByText('NUPEE • Endodontia Integrada')).toBeInTheDocument();
    expect(screen.getByText('Profa. Dra. Helena')).toBeInTheDocument();
    expect(screen.getByText('Mariana Costa')).toBeInTheDocument();
    const marianaCardImage = screen.getByRole('img', { name: 'Foto de Mariana Costa' });
    expect(marianaCardImage).toHaveAttribute('src', '/api/public/media/team/member-3.jpg');
    expect(screen.queryByText('Lucas Andrade Silva')).not.toBeInTheDocument();
  });

  it('redirects to /login with expiration notice on unexpected 401 during /admin/equipe action', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      const url = String(input);
      const method = init?.method ?? 'GET';
      if (url === '/api/auth/me' && method === 'GET') {
        return new Response(
          JSON.stringify({ id: '1', name: 'Admin NUPEE', email: 'admin@nupee.edu.br' }),
          { status: 200 },
        );
      }
      if (url === '/api/admin/team' && method === 'GET') {
        return new Response(
          JSON.stringify([
            {
              id: '2',
              name: 'Lucas Andrade',
              category: 'STUDENT',
              isCoordinator: false,
              role: 'Pesquisador discente',
              bio: null,
              photoUrl: null,
              links: null,
              active: true,
              displayOrder: 0,
            },
          ]),
          { status: 200 },
        );
      }
      if (url === '/api/admin/team/2/status' && method === 'PATCH') {
        return new Response(
          JSON.stringify({ status: 401, message: 'Autenticação necessária.', fieldErrors: [] }),
          { status: 401 },
        );
      }
      return new Response(null, { status: 404 });
    });

    const user = userEvent.setup();
    renderAt('/admin/equipe');

    await screen.findByText('Lucas Andrade');
    await user.click(screen.getByRole('button', { name: 'Desativar integrante' }));
    await user.click(screen.getByRole('button', { name: 'Confirmar desativação' }));

    await waitFor(() => {
      expect(screen.getByRole('heading', { name: 'Acesso restrito' })).toBeInTheDocument();
    });
    expect(screen.getByText('Sua sessão expirou. Faça login novamente.')).toBeInTheDocument();
  });
});
