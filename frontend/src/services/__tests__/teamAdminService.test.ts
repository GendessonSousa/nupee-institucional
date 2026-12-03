import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { resetApiClientState } from '../apiClient';
import { teamAdminService } from '../teamAdminService';

describe('teamAdminService', () => {
  beforeEach(() => {
    resetApiClientState();
    document.cookie = 'XSRF-TOKEN=csrf-team';
    vi.restoreAllMocks();
  });

  afterEach(() => {
    vi.unstubAllEnvs();
    vi.resetModules();
  });

  it('calls CRUD, status, reorder, and photo endpoints with expected contracts', async () => {
    const sampleMember = {
      id: '10',
      name: 'Dra. Beatriz Nunes',
      category: 'FACULTY' as const,
      isCoordinator: true,
      role: 'Coordenadora',
      bio: 'Docente de Endodontia.',
      photoUrl: null,
      links: { lattesUrl: 'https://lattes.cnpq.br/10' },
      active: true,
      displayOrder: 0,
    };

    const fetchSpy = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(new Response(JSON.stringify([sampleMember]), { status: 200 }))
      .mockResolvedValueOnce(new Response(JSON.stringify(sampleMember), { status: 201 }))
      .mockResolvedValueOnce(new Response(JSON.stringify(sampleMember), { status: 200 }))
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ ...sampleMember, active: false }), { status: 200 }),
      )
      .mockResolvedValueOnce(new Response(JSON.stringify([sampleMember]), { status: 200 }))
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({ ...sampleMember, photoUrl: '/api/public/media/team/abc.jpg' }),
          { status: 200 },
        ),
      )
      .mockResolvedValueOnce(new Response(JSON.stringify(sampleMember), { status: 200 }));

    const list = await teamAdminService.listMembers();
    expect(list).toHaveLength(1);
    expect(fetchSpy).toHaveBeenNthCalledWith(1, '/api/admin/team', expect.objectContaining({ method: 'GET' }));

    await teamAdminService.createMember({
      name: sampleMember.name,
      category: 'FACULTY',
      isCoordinator: true,
      role: 'Coordenadora',
      bio: 'Docente de Endodontia.',
      lattesUrl: 'https://lattes.cnpq.br/10',
      active: true,
      displayOrder: 0,
    });
    expect(fetchSpy).toHaveBeenNthCalledWith(2, '/api/admin/team', expect.objectContaining({ method: 'POST' }));

    await teamAdminService.updateMember('10', {
      name: sampleMember.name,
      category: 'FACULTY',
      isCoordinator: true,
      role: 'Coordenadora',
      bio: 'Docente de Endodontia.',
      lattesUrl: 'https://lattes.cnpq.br/10',
      active: true,
      displayOrder: 0,
    });
    expect(fetchSpy).toHaveBeenNthCalledWith(3, '/api/admin/team/10', expect.objectContaining({ method: 'PUT' }));

    const toggled = await teamAdminService.updateMemberStatus('10', false);
    expect(toggled.active).toBe(false);
    expect(fetchSpy).toHaveBeenNthCalledWith(
      4,
      '/api/admin/team/10/status',
      expect.objectContaining({ method: 'PATCH', body: JSON.stringify({ active: false }) }),
    );

    await teamAdminService.reorderMembers([{ id: 10, displayOrder: 0 }]);
    expect(fetchSpy).toHaveBeenNthCalledWith(
      5,
      '/api/admin/team/reorder',
      expect.objectContaining({
        method: 'PATCH',
        body: JSON.stringify({ items: [{ id: 10, displayOrder: 0 }] }),
      }),
    );

    const file = new File(['jpegbytes'], 'retrato.jpg', { type: 'image/jpeg' });
    const withPhoto = await teamAdminService.uploadMemberPhoto('10', file);
    expect(withPhoto.photoUrl).toBe('/api/public/media/team/abc.jpg');
    const uploadCall = fetchSpy.mock.calls[5]!;
    expect(uploadCall[0]).toBe('/api/admin/team/10/photo');
    expect(uploadCall[1]?.body).toBeInstanceOf(FormData);
    expect((uploadCall[1]?.body as FormData).get('file')).toBe(file);

    await teamAdminService.deleteMemberPhoto('10');
    expect(fetchSpy).toHaveBeenNthCalledWith(
      7,
      '/api/admin/team/10/photo',
      expect.objectContaining({ method: 'DELETE' }),
    );
  });

  it('normalizes returned photoUrl values using trimmed VITE_API_BASE_URL across team admin endpoints', async () => {
    vi.stubEnv('VITE_API_BASE_URL', '  https://api.nupee.edu.br/  ');
    vi.resetModules();

    const { teamAdminService: configuredService } = await import('../teamAdminService');
    const baseMember = {
      id: '22',
      name: 'Prof. Ricardo Mendes',
      category: 'FACULTY' as const,
      isCoordinator: false,
      role: 'Docente',
      bio: null,
      photoUrl: '/api/public/media/team/ricardo.jpg',
      links: null,
      active: true,
      displayOrder: 0,
    };

    vi.spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify([
            baseMember,
            { ...baseMember, id: '23', name: 'Sem Foto', photoUrl: null },
          ]),
          { status: 200 },
        ),
      )
      .mockResolvedValueOnce(new Response(JSON.stringify(baseMember), { status: 200 }))
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({ ...baseMember, photoUrl: '/api/public/media/team/ricardo-v2.jpg' }),
          { status: 200 },
        ),
      )
      .mockResolvedValueOnce(
        new Response(JSON.stringify([{ ...baseMember, displayOrder: 1 }]), { status: 200 }),
      )
      .mockResolvedValueOnce(new Response(JSON.stringify({ ...baseMember, photoUrl: null }), { status: 200 }));

    const members = await configuredService.listMembers();
    expect(members[0]?.photoUrl).toBe('https://api.nupee.edu.br/api/public/media/team/ricardo.jpg');
    expect(members[1]?.photoUrl).toBeNull();

    const fetched = await configuredService.getMember('22');
    expect(fetched.photoUrl).toBe('https://api.nupee.edu.br/api/public/media/team/ricardo.jpg');

    const file = new File(['imgbytes'], 'ricardo-v2.jpg', { type: 'image/jpeg' });
    const uploaded = await configuredService.uploadMemberPhoto('22', file);
    expect(uploaded.photoUrl).toBe('https://api.nupee.edu.br/api/public/media/team/ricardo-v2.jpg');

    const reordered = await configuredService.reorderMembers([{ id: 22, displayOrder: 1 }]);
    expect(reordered[0]?.photoUrl).toBe('https://api.nupee.edu.br/api/public/media/team/ricardo.jpg');

    const deleted = await configuredService.deleteMemberPhoto('22');
    expect(deleted.photoUrl).toBeNull();
  });
});
