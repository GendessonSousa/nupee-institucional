import { beforeEach, describe, expect, it, vi } from 'vitest';
import { resetApiClientState } from '../apiClient';
import { teamAdminService } from '../teamAdminService';

describe('teamAdminService', () => {
  beforeEach(() => {
    resetApiClientState();
    document.cookie = 'XSRF-TOKEN=csrf-team';
    vi.restoreAllMocks();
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
});
