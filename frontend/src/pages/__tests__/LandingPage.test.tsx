import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { resetApiClientState } from '../../services/apiClient';
import { INSTITUTIONAL_TEST_FIXTURE } from '../../test/fixtures/institutionalFixture';
import type { TeamMember } from '../../types/team';
import { LandingPage } from '../LandingPage';

const SAMPLE_TEAM: TeamMember[] = [
  {
    id: '1',
    name: 'Profa. Dra. Patrícia Almeida',
    category: 'FACULTY',
    isCoordinator: true,
    role: 'Coordenadora Geral',
    bio: 'Docente responsável pelo núcleo.',
    photoUrl: '/api/public/media/team/patricia.jpg',
    links: { lattesUrl: 'https://lattes.cnpq.br/111' },
    active: true,
    displayOrder: 0,
  },
  {
    id: '2',
    name: 'Prof. Ricardo Souza',
    category: 'FACULTY',
    isCoordinator: false,
    role: null,
    bio: null,
    photoUrl: null,
    links: null,
    active: true,
    displayOrder: 1,
  },
  {
    id: '3',
    name: 'Mariana Costa',
    category: 'STUDENT',
    isCoordinator: false,
    role: 'Iniciação Científica',
    bio: null,
    photoUrl: '/api/public/media/team/mariana.jpg',
    links: { lattesUrl: 'https://lattes.cnpq.br/333' },
    active: true,
    displayOrder: 2,
  },
];

describe('LandingPage public API integration', () => {
  beforeEach(() => {
    resetApiClientState();
    vi.restoreAllMocks();
  });

  it('loads institutional info and active team in parallel, rendering dynamic links, validation notices, and handling nullable fields', async () => {
    const institutionalWithoutQuote = {
      ...INSTITUTIONAL_TEST_FIXTURE,
      heroEyebrow: 'NUPEE • Oficial API',
      partner: {
        name: 'Instituto Odontológico Parceiro',
        description: 'Parceria científica atualizada.',
        url: 'https://parceiro.edu.br',
      },
      quoteText: null,
      quoteAuthor: null,
      contact: {
        email: 'oficial@nupee.edu.br',
        instagramHandle: '@nupee_oficial',
        instagramUrl: 'https://instagram.com/nupee_oficial',
      },
    };

    const calledUrls: string[] = [];
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = String(input);
      calledUrls.push(url);
      if (url === '/api/public/institutional') {
        return new Response(JSON.stringify(institutionalWithoutQuote), { status: 200 });
      }
      if (url === '/api/public/team') {
        return new Response(JSON.stringify(SAMPLE_TEAM), { status: 200 });
      }
      return new Response(null, { status: 404 });
    });

    render(<LandingPage />);

    expect(await screen.findByText('NUPEE • Oficial API')).toBeInTheDocument();
    expect(calledUrls).toContain('/api/public/institutional');
    expect(calledUrls).toContain('/api/public/team');

    // Quote nula omitida, link de parceria usa partner.name dinamicamente com aviso de nova aba e avisos de validação preservados
    expect(screen.queryByText(/Citação preliminar/i)).not.toBeInTheDocument();
    expect(
      screen.getByRole('link', {
        name: 'Acessar site institucional de Instituto Odontológico Parceiro (abre em nova aba)',
      }),
    ).toHaveAttribute('href', 'https://parceiro.edu.br');
    expect(screen.getByText('Textos e marca provisórios • Em validação (Issue #4)')).toBeInTheDocument();
    expect(
      screen.getByText('Conteúdo institucional preliminar • Em validação (Issue #4)'),
    ).toBeInTheDocument();

    // Contatos dinâmicos (com indicação de nova aba) e equipe com foto coletiva + individuais + Lattes acessíveis
    expect(screen.getByRole('link', { name: 'oficial@nupee.edu.br' })).toHaveAttribute(
      'href',
      'mailto:oficial@nupee.edu.br',
    );
    expect(
      screen.getByRole('link', { name: '@nupee_oficial (Instagram, abre em nova aba)' }),
    ).toHaveAttribute('href', 'https://instagram.com/nupee_oficial');
    expect(screen.getByAltText('Fotografia coletiva da equipe do NUPEE reunida em ambiente clínico')).toBeInTheDocument();
    expect(await screen.findByText('Profa. Dra. Patrícia Almeida')).toBeInTheDocument();
    expect(screen.getByText('Prof. Ricardo Souza')).toBeInTheDocument();
    expect(screen.getByText('Mariana Costa')).toBeInTheDocument();
    expect(
      screen.getByRole('link', {
        name: 'Currículo Lattes de Profa. Dra. Patrícia Almeida (abre em nova aba)',
      }),
    ).toHaveAttribute('href', 'https://lattes.cnpq.br/111');
    expect(
      screen.getByRole('link', {
        name: 'Currículo Lattes de Mariana Costa (abre em nova aba)',
      }),
    ).toHaveAttribute('href', 'https://lattes.cnpq.br/333');
    expect(screen.getByAltText('Retrato de Profa. Dra. Patrícia Almeida')).toHaveAttribute(
      'src',
      '/api/public/media/team/patricia.jpg',
    );
    expect(screen.getByAltText('Foto de Mariana Costa')).toHaveAttribute(
      'src',
      '/api/public/media/team/mariana.jpg',
    );
  });

  it('handles empty active team gracefully without rendering provisional mock names', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = String(input);
      if (url === '/api/public/institutional') {
        return new Response(JSON.stringify(INSTITUTIONAL_TEST_FIXTURE), { status: 200 });
      }
      if (url === '/api/public/team') {
        return new Response(JSON.stringify([]), { status: 200 });
      }
      return new Response(null, { status: 404 });
    });

    render(<LandingPage />);

    expect(await screen.findByText('Nenhum integrante ativo divulgado no momento.')).toBeInTheDocument();
    expect(screen.queryByText('Ana Ester Teles Castro')).not.toBeInTheDocument();
    expect(screen.getByText(INSTITUTIONAL_TEST_FIXTURE.heroEyebrow)).toBeInTheDocument();
  });

  it('isolates institutional failure from team loading and retries only the failed institutional request', async () => {
    let institutionalAttempts = 0;
    let teamAttempts = 0;

    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = String(input);
      if (url === '/api/public/institutional') {
        institutionalAttempts += 1;
        if (institutionalAttempts === 1) {
          return new Response(
            JSON.stringify({ status: 500, message: 'Erro institucional temporário.', fieldErrors: [] }),
            { status: 500 },
          );
        }
        return new Response(JSON.stringify(INSTITUTIONAL_TEST_FIXTURE), { status: 200 });
      }
      if (url === '/api/public/team') {
        teamAttempts += 1;
        return new Response(JSON.stringify(SAMPLE_TEAM), { status: 200 });
      }
      return new Response(null, { status: 404 });
    });

    const user = userEvent.setup();
    render(<LandingPage />);

    // Equipe carrega normalmente e Header/Footer continuam presentes sem expor contatos provisórios
    expect(await screen.findByText('Profa. Dra. Patrícia Almeida')).toBeInTheDocument();
    expect(screen.getByRole('navigation', { name: 'Navegação principal' })).toBeInTheDocument();
    expect(screen.getByRole('alert')).toHaveTextContent('Erro institucional temporário.');
    expect(screen.queryByRole('link', { name: INSTITUTIONAL_TEST_FIXTURE.contact.email })).not.toBeInTheDocument();
    expect(screen.queryByText(INSTITUTIONAL_TEST_FIXTURE.footerSummary)).not.toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Tentar novamente' }));

    expect(await screen.findByText(INSTITUTIONAL_TEST_FIXTURE.heroEyebrow)).toBeInTheDocument();
    expect(institutionalAttempts).toBe(2);
    expect(teamAttempts).toBe(1);
  });

  it('isolates team failure from institutional content and retries only team endpoint', async () => {
    let institutionalAttempts = 0;
    let teamAttempts = 0;

    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = String(input);
      if (url === '/api/public/institutional') {
        institutionalAttempts += 1;
        return new Response(JSON.stringify(INSTITUTIONAL_TEST_FIXTURE), { status: 200 });
      }
      if (url === '/api/public/team') {
        teamAttempts += 1;
        if (teamAttempts === 1) {
          return new Response(
            JSON.stringify({ status: 503, message: 'Equipe temporariamente indisponível.', fieldErrors: [] }),
            { status: 503 },
          );
        }
        return new Response(JSON.stringify(SAMPLE_TEAM), { status: 200 });
      }
      return new Response(null, { status: 404 });
    });

    const user = userEvent.setup();
    render(<LandingPage />);

    expect(await screen.findByText(INSTITUTIONAL_TEST_FIXTURE.heroEyebrow)).toBeInTheDocument();
    const teamSection = screen.getByRole('region', { name: /Coordenação, docentes/i });
    expect(await within(teamSection).findByRole('alert')).toHaveTextContent(
      'Equipe temporariamente indisponível.',
    );

    await user.click(within(teamSection).getByRole('button', { name: 'Tentar novamente' }));

    expect(await screen.findByText('Profa. Dra. Patrícia Almeida')).toBeInTheDocument();
    expect(institutionalAttempts).toBe(1);
    expect(teamAttempts).toBe(2);
  });

  it('handles simultaneous failure of both APIs without provisional fallback and cancels pending requests on unmount', async () => {
    const signals: AbortSignal[] = [];
    vi.spyOn(globalThis, 'fetch')
      .mockRejectedValueOnce(new TypeError('Institutional network error'))
      .mockRejectedValueOnce(new TypeError('Team network error'));

    const user = userEvent.setup();
    const { rerender } = render(<LandingPage />);

    await waitFor(() => {
      expect(screen.getAllByRole('alert')).toHaveLength(2);
    });
    expect(screen.queryByText(INSTITUTIONAL_TEST_FIXTURE.heroDescription)).not.toBeInTheDocument();
    expect(screen.queryByText('Ana Ester Teles Castro')).not.toBeInTheDocument();
    expect(screen.getByRole('navigation', { name: 'Navegação principal' })).toBeInTheDocument();

    // Confirma que uma nova tentativa cria AbortSignals que são cancelados ao desmontar
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (_input, init) => {
      if (init?.signal) {
        signals.push(init.signal);
      }
      return new Promise<Response>(() => {});
    });

    const retryButtons = screen.getAllByRole('button', { name: 'Tentar novamente' });
    await user.click(retryButtons[0]!);
    await user.click(retryButtons[1]!);

    expect(signals).toHaveLength(2);
    expect(signals.every((s) => !s.aborted)).toBe(true);

    rerender(<div />);
    expect(signals.every((s) => s.aborted)).toBe(true);
  });

  it('falls back gracefully when member photo images fail to load', async () => {
    vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = String(input);
      if (url === '/api/public/institutional') {
        return new Response(JSON.stringify(INSTITUTIONAL_TEST_FIXTURE), { status: 200 });
      }
      if (url === '/api/public/team') {
        return new Response(JSON.stringify(SAMPLE_TEAM), { status: 200 });
      }
      return new Response(null, { status: 404 });
    });

    render(<LandingPage />);

    const coordinatorImg = await screen.findByAltText('Retrato de Profa. Dra. Patrícia Almeida');
    const studentImg = screen.getByAltText('Foto de Mariana Costa');

    fireEvent.error(coordinatorImg);
    fireEvent.error(studentImg);

    await waitFor(() => {
      expect(screen.queryByAltText('Retrato de Profa. Dra. Patrícia Almeida')).not.toBeInTheDocument();
    });
    expect(screen.queryByAltText('Foto de Mariana Costa')).not.toBeInTheDocument();
    expect(screen.getByText('Profa. Dra. Patrícia Almeida')).toBeInTheDocument();
    expect(screen.getByText('Mariana Costa')).toBeInTheDocument();
  });
});
