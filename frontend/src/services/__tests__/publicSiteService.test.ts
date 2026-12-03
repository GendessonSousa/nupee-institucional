import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { INSTITUTIONAL_TEST_FIXTURE } from '../../test/fixtures/institutionalFixture';
import { resetApiClientState, setUnauthorizedHandler } from '../apiClient';
import { publicSiteService } from '../publicSiteService';

describe('publicSiteService', () => {
  beforeEach(() => {
    resetApiClientState();
    vi.restoreAllMocks();
  });

  afterEach(() => {
    vi.unstubAllEnvs();
    vi.resetModules();
  });

  it('fetches public institutional info and team without invoking unauthorizedHandler', async () => {
    const onUnauthorized = vi.fn();
    setUnauthorizedHandler(onUnauthorized);

    const fetchSpy = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(new Response(JSON.stringify(INSTITUTIONAL_TEST_FIXTURE), { status: 200 }))
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify([
            {
              id: '1',
              name: 'Profa. Dra. Helena',
              category: 'FACULTY',
              isCoordinator: true,
              role: 'Coordenadora',
              bio: null,
              photoUrl: '/api/public/media/team/helena.jpg',
              links: null,
              active: true,
              displayOrder: 0,
            },
            {
              id: '2',
              name: 'Discente Sem Foto',
              category: 'STUDENT',
              isCoordinator: false,
              role: null,
              bio: null,
              photoUrl: null,
              links: null,
              active: true,
              displayOrder: 1,
            },
          ]),
          { status: 200 },
        ),
      )
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ status: 401, message: 'Não autorizado', fieldErrors: [] }), {
          status: 401,
        }),
      );

    const info = await publicSiteService.getPublicInstitutional();
    const team = await publicSiteService.getPublicTeam();

    expect(info.heroEyebrow).toBe(INSTITUTIONAL_TEST_FIXTURE.heroEyebrow);
    expect(team).toHaveLength(2);
    expect(team[0]!.photoUrl).toBe('/api/public/media/team/helena.jpg');
    expect(team[1]!.photoUrl).toBeNull();
    expect(fetchSpy).toHaveBeenNthCalledWith(
      1,
      '/api/public/institutional',
      expect.objectContaining({ method: 'GET', credentials: 'include' }),
    );
    expect(fetchSpy).toHaveBeenNthCalledWith(
      2,
      '/api/public/team',
      expect.objectContaining({ method: 'GET', credentials: 'include' }),
    );

    await expect(publicSiteService.getPublicInstitutional()).rejects.toMatchObject({ status: 401 });
    expect(onUnauthorized).not.toHaveBeenCalled();
  });

  it('prefixes relative photoUrl with VITE_API_BASE_URL when configured', async () => {
    vi.stubEnv('VITE_API_BASE_URL', 'https://api.nupee.edu.br/');
    vi.resetModules();

    const { publicSiteService: configuredService } = await import('../publicSiteService');
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      new Response(
        JSON.stringify([
          {
            id: '10',
            name: 'Docente Remoto',
            category: 'FACULTY',
            isCoordinator: true,
            role: null,
            bio: null,
            photoUrl: '/api/public/media/team/remoto.jpg',
            links: null,
            active: true,
            displayOrder: 0,
          },
        ]),
        { status: 200 },
      ),
    );

    const team = await configuredService.getPublicTeam();
    expect(fetchSpy).toHaveBeenCalledWith(
      'https://api.nupee.edu.br/api/public/team',
      expect.objectContaining({ method: 'GET' }),
    );
    expect(team[0]!.photoUrl).toBe('https://api.nupee.edu.br/api/public/media/team/remoto.jpg');
  });
});
