import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { resetApiClientState } from '../../services/apiClient';
import type { TeamMember } from '../../types/team';
import { AdminTeamPage } from '../AdminTeamPage';

const COORDINATOR: TeamMember = {
  id: '1',
  name: 'Prof. Dr. Coordenador',
  category: 'FACULTY',
  isCoordinator: true,
  role: 'Coordenador',
  bio: 'Liderança acadêmica.',
  photoUrl: '/api/public/media/team/coord.jpg',
  links: { lattesUrl: 'http://lattes.cnpq.br/1' },
  active: true,
  displayOrder: 0,
};

const STUDENT_A: TeamMember = {
  id: '2',
  name: 'Ana Beatriz',
  category: 'STUDENT',
  isCoordinator: false,
  role: 'Pesquisadora discente',
  bio: null,
  photoUrl: null,
  links: null,
  active: true,
  displayOrder: 0,
};

const STUDENT_B_INACTIVE: TeamMember = {
  id: '3',
  name: 'Bruno Henrique',
  category: 'STUDENT',
  isCoordinator: false,
  role: 'Egresso',
  bio: null,
  photoUrl: null,
  links: null,
  active: false,
  displayOrder: 0,
};

describe('AdminTeamPage', () => {
  beforeEach(() => {
    resetApiClientState();
    document.cookie = 'XSRF-TOKEN=csrf-team-page';
    vi.restoreAllMocks();
  });

  it('handles load failure with retry and shows empty state when no members exist', async () => {
    const fetchSpy = vi
      .spyOn(globalThis, 'fetch')
      .mockRejectedValueOnce(new TypeError('Network failure'))
      .mockResolvedValueOnce(new Response(JSON.stringify([]), { status: 200 }));

    const user = userEvent.setup();
    render(<AdminTeamPage />);

    await waitFor(() => {
      expect(screen.getByRole('alert')).toHaveTextContent(
        'Não foi possível carregar os integrantes da equipe.',
      );
    });

    await user.click(screen.getByRole('button', { name: 'Tentar novamente' }));

    await waitFor(() => {
      expect(screen.getByText('Nenhum integrante cadastrado até o momento.')).toBeInTheDocument();
    });
    expect(fetchSpy).toHaveBeenCalledTimes(2);
  });

  it('lists active and inactive members, toggles status with deactivation confirmation, and reorders within groups', async () => {
    let serverMembers: TeamMember[] = [COORDINATOR, STUDENT_A, STUDENT_B_INACTIVE];

    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
      const url = String(input);
      const method = init?.method ?? 'GET';

      if (url === '/api/admin/team' && method === 'GET') {
        return new Response(JSON.stringify(serverMembers), { status: 200 });
      }

      if (url === '/api/admin/team/2/status' && method === 'PATCH') {
        const body = JSON.parse(String(init?.body)) as { active: boolean };
        serverMembers = serverMembers.map((m) => (m.id === '2' ? { ...m, active: body.active } : m));
        return new Response(JSON.stringify(serverMembers.find((m) => m.id === '2')), { status: 200 });
      }

      if (url === '/api/admin/team/reorder' && method === 'PATCH') {
        const body = JSON.parse(String(init?.body)) as {
          items: Array<{ id: number; displayOrder: number }>;
        };
        const orderMap = new Map(body.items.map((item) => [String(item.id), item.displayOrder]));
        serverMembers = serverMembers
          .map((m) => (orderMap.has(m.id) ? { ...m, displayOrder: orderMap.get(m.id)! } : m))
          .sort(
            (a, b) =>
              Number(Boolean(b.isCoordinator)) - Number(Boolean(a.isCoordinator)) ||
              a.displayOrder - b.displayOrder ||
              a.name.localeCompare(b.name, 'pt-BR'),
          );
        return new Response(JSON.stringify(serverMembers), { status: 200 });
      }

      return new Response(null, { status: 404 });
    });

    const user = userEvent.setup();
    render(<AdminTeamPage />);

    const coordinatorGroup = await screen.findByRole('region', { name: 'Coordenação' });
    const regularGroup = screen.getByRole('region', {
      name: 'Docentes e discentes pesquisadores',
    });

    expect(within(coordinatorGroup).getByText('Prof. Dr. Coordenador')).toBeInTheDocument();
    expect(within(coordinatorGroup).getByRole('button', { name: 'Subir Prof. Dr. Coordenador na ordem' })).toBeDisabled();
    expect(within(coordinatorGroup).getByRole('button', { name: 'Descer Prof. Dr. Coordenador na ordem' })).toBeDisabled();

    expect(within(regularGroup).getByText('Ana Beatriz')).toBeInTheDocument();
    expect(within(regularGroup).getByText('Bruno Henrique')).toBeInTheDocument();
    expect(within(regularGroup).getByText('Inativo')).toBeInTheDocument();

    // Desativar integrante exige confirmação; cancelar mantém status
    await user.click(within(regularGroup).getByRole('button', { name: 'Desativar integrante' }));
    const confirmDialog = screen.getByRole('dialog', { name: 'Desativar integrante?' });
    await user.click(within(confirmDialog).getByRole('button', { name: 'Cancelar' }));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();

    await user.click(within(regularGroup).getByRole('button', { name: 'Desativar integrante' }));
    await user.click(screen.getByRole('button', { name: 'Confirmar desativação' }));

    await waitFor(() => {
      expect(screen.getByText('Integrante "Ana Beatriz" desativado com sucesso.')).toBeInTheDocument();
    });

    // Reativação direta de integrante inativo
    await user.click(within(regularGroup).getAllByRole('button', { name: 'Ativar integrante' })[0]!);
    await waitFor(() => {
      expect(screen.getByText('Integrante "Ana Beatriz" ativado com sucesso.')).toBeInTheDocument();
    });

    // Subir Bruno Henrique resolve empate displayOrder=0 sequencialmente no grupo sem tocar no Coordenador
    await user.click(
      within(regularGroup).getByRole('button', { name: 'Subir Bruno Henrique na ordem' }),
    );
    await waitFor(() => {
      expect(screen.getByText('Ordem de exibição da equipe atualizada com sucesso.')).toBeInTheDocument();
    });

    const reorderCall = fetchSpy.mock.calls.find(([url]) => url === '/api/admin/team/reorder')!;
    expect(JSON.parse(String(reorderCall[1]?.body))).toEqual({
      items: [
        { id: 3, displayOrder: 0 },
        { id: 2, displayOrder: 1 },
      ],
    });
  });

  it('creates and edits a member and surfaces reorder server failures safely', async () => {
    const fetchSpy = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(new Response(JSON.stringify([STUDENT_A, STUDENT_B_INACTIVE]), { status: 200 }))
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({
            id: '4',
            name: 'Carlos Eduardo',
            category: 'FACULTY',
            isCoordinator: false,
            role: 'Docente',
            bio: null,
            photoUrl: null,
            links: null,
            active: true,
            displayOrder: 1,
          }),
          { status: 201 },
        ),
      )
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({
            ...STUDENT_A,
            name: 'Ana Beatriz Atualizada',
          }),
          { status: 200 },
        ),
      )
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({ status: 500, message: 'Falha ao salvar nova ordenação.', fieldErrors: [] }),
          { status: 500 },
        ),
      );

    const user = userEvent.setup();
    render(<AdminTeamPage />);

    await screen.findByText('Ana Beatriz');

    await user.click(screen.getByRole('button', { name: 'Novo integrante' }));
    await user.type(screen.getByLabelText(/Nome completo/i), 'Carlos Eduardo');
    await user.selectOptions(screen.getByLabelText(/Categoria/i), 'FACULTY');
    await user.type(screen.getByLabelText(/Cargo ou atuação/i), 'Docente');
    await user.click(screen.getByRole('button', { name: 'Cadastrar integrante' }));

    await waitFor(() => {
      expect(screen.getByText('Integrante "Carlos Eduardo" cadastrado com sucesso.')).toBeInTheDocument();
    });
    expect(screen.getByText('Carlos Eduardo')).toBeInTheDocument();

    await user.click(screen.getAllByRole('button', { name: 'Editar' })[0]!);
    const nameInput = screen.getByLabelText(/Nome completo/i);
    await user.clear(nameInput);
    await user.type(nameInput, 'Ana Beatriz Atualizada');
    await user.click(screen.getByRole('button', { name: 'Salvar alterações' }));

    await waitFor(() => {
      expect(
        screen.getByText('Dados de "Ana Beatriz Atualizada" atualizados com sucesso.'),
      ).toBeInTheDocument();
    });

    await user.click(screen.getByRole('button', { name: 'Descer Ana Beatriz Atualizada na ordem' }));
    await waitFor(() => {
      expect(screen.getByRole('alert')).toHaveTextContent('Falha ao salvar nova ordenação.');
    });
    expect(fetchSpy).toHaveBeenCalledTimes(4);
  });

  it('keeps newly created member in edit mode after post-create photo failure even when nextDisplayOrder changes, and retries without duplicating creation', async () => {
    const createdMember: TeamMember = {
      id: '99',
      name: 'Profa. Fernanda Costa',
      category: 'FACULTY',
      isCoordinator: false,
      role: 'Docente pesquisadora',
      bio: null,
      photoUrl: null,
      links: null,
      active: true,
      displayOrder: 5,
    };
    const createdWithPhoto: TeamMember = {
      ...createdMember,
      photoUrl: '/api/public/media/team/fernanda.jpg',
    };

    const fetchSpy = vi
      .spyOn(globalThis, 'fetch')
      .mockImplementation(async (input, init) => {
        const url = String(input);
        const method = init?.method ?? 'GET';

        if (url === '/api/admin/team' && method === 'GET') {
          return new Response(JSON.stringify([STUDENT_A]), { status: 200 });
        }
        if (url === '/api/admin/team' && method === 'POST') {
          return new Response(JSON.stringify(createdMember), { status: 201 });
        }
        if (url === '/api/admin/team/99/photo' && method === 'POST') {
          const photoAttempts = fetchSpy.mock.calls.filter(
            ([callUrl, callInit]) =>
              String(callUrl) === '/api/admin/team/99/photo' && callInit?.method === 'POST',
          ).length;
          if (photoAttempts === 1) {
            return new Response(
              JSON.stringify({ status: 500, message: 'Erro ao processar foto.', fieldErrors: [] }),
              { status: 500 },
            );
          }
          return new Response(JSON.stringify(createdWithPhoto), { status: 200 });
        }
        return new Response(null, { status: 404 });
      });

    vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:fernanda-preview');
    vi.spyOn(URL, 'revokeObjectURL').mockImplementation(() => {});

    const user = userEvent.setup();
    render(<AdminTeamPage />);

    await screen.findByText('Ana Beatriz');
    await user.click(screen.getByRole('button', { name: 'Novo integrante' }));

    await user.type(screen.getByLabelText(/Nome completo/i), 'Profa. Fernanda Costa');
    await user.selectOptions(screen.getByLabelText(/Categoria/i), 'FACULTY');
    await user.type(screen.getByLabelText(/Cargo ou atuação/i), 'Docente pesquisadora');
    const orderInput = screen.getByLabelText(/Ordem de exibição/i);
    await user.clear(orderInput);
    await user.type(orderInput, '5');

    const photoFile = new File(['jpgdata'], 'fernanda.jpg', { type: 'image/jpeg' });
    await user.upload(screen.getByLabelText(/Fotografia individual/i), photoFile);

    await user.click(screen.getByRole('button', { name: 'Cadastrar integrante' }));

    await waitFor(() => {
      expect(screen.getByRole('heading', { name: 'Editar integrante' })).toBeInTheDocument();
    });
    expect(
      screen.getByText(
        'O integrante foi cadastrado, mas não foi possível concluir o envio da foto. Tente enviar novamente abaixo ou feche para continuar.',
      ),
    ).toBeInTheDocument();
    expect(screen.getByText('Erro ao processar foto.')).toBeInTheDocument();
    expect(screen.getAllByText('Profa. Fernanda Costa')).toHaveLength(1);

    await user.click(screen.getByRole('button', { name: 'Tentar enviar foto novamente' }));

    await waitFor(() => {
      expect(screen.getByText('Foto atualizada com sucesso.')).toBeInTheDocument();
    });

    await user.click(screen.getByRole('button', { name: 'Fechar' }));

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(screen.getAllByText('Profa. Fernanda Costa')).toHaveLength(1);
    expect(screen.getByAltText('Foto de Profa. Fernanda Costa')).toHaveAttribute(
      'src',
      '/api/public/media/team/fernanda.jpg',
    );

    const postCreateCalls = fetchSpy.mock.calls.filter(
      ([callUrl, callInit]) => String(callUrl) === '/api/admin/team' && callInit?.method === 'POST',
    );
    const postPhotoCalls = fetchSpy.mock.calls.filter(
      ([callUrl, callInit]) =>
        String(callUrl) === '/api/admin/team/99/photo' && callInit?.method === 'POST',
    );
    expect(postCreateCalls).toHaveLength(1);
    expect(postPhotoCalls).toHaveLength(2);
  });

  it('manages focus, Tab trapping, Escape, and focus restoration in the deactivation confirmation dialog', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      new Response(JSON.stringify([STUDENT_A]), { status: 200 }),
    );

    const user = userEvent.setup();
    render(<AdminTeamPage />);

    const deactivateBtn = await screen.findByRole('button', { name: 'Desativar integrante' });
    deactivateBtn.focus();
    expect(deactivateBtn).toHaveFocus();

    await user.click(deactivateBtn);
    const dialog = screen.getByRole('dialog', { name: 'Desativar integrante?' });
    expect(within(dialog).getByRole('heading', { level: 2, name: 'Desativar integrante?' })).toBeInTheDocument();
    const cancelBtn = within(dialog).getByRole('button', { name: 'Cancelar' });
    const confirmBtn = within(dialog).getByRole('button', { name: 'Confirmar desativação' });

    expect(cancelBtn).toHaveFocus();

    await user.tab();
    expect(confirmBtn).toHaveFocus();

    await user.tab();
    expect(cancelBtn).toHaveFocus();

    await user.tab({ shift: true });
    expect(confirmBtn).toHaveFocus();

    await user.keyboard('{Escape}');
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(deactivateBtn).toHaveFocus();
  });

  it('aborts pending reload signal on unmount and prevents stale load updates', async () => {
    let capturedSignal: AbortSignal | undefined;
    vi.spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ status: 500, message: 'Falha inicial', fieldErrors: [] }), {
          status: 500,
        }),
      )
      .mockImplementationOnce(async (_input, init) => {
        capturedSignal = init?.signal as AbortSignal | undefined;
        return new Promise<Response>(() => {});
      });

    const user = userEvent.setup();
    const { unmount } = render(<AdminTeamPage />);

    await waitFor(() => {
      expect(screen.getByRole('button', { name: 'Tentar novamente' })).toBeInTheDocument();
    });

    await user.click(screen.getByRole('button', { name: 'Tentar novamente' }));
    expect(capturedSignal).toBeInstanceOf(AbortSignal);
    expect(capturedSignal?.aborted).toBe(false);

    unmount();
    expect(capturedSignal?.aborted).toBe(true);
  });
});
