import { beforeEach, describe, expect, it, vi } from 'vitest';
import {
  apiRequest,
  getCookie,
  resetApiClientState,
  setUnauthorizedHandler,
} from '../apiClient';
import { ApiError } from '../../types/api';

function clearCookies() {
  for (const part of document.cookie.split(';')) {
    const name = part.split('=')[0]?.trim();
    if (name) {
      document.cookie = `${name}=; Max-Age=0; path=/`;
    }
  }
}

describe('apiClient', () => {
  beforeEach(() => {
    resetApiClientState();
    clearCookies();
    vi.restoreAllMocks();
  });

  it('sends credentials include and handles 204 No Content without JSON error', async () => {
    document.cookie = 'XSRF-TOKEN=token-inicial';
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      new Response(null, { status: 204 }),
    );

    const result = await apiRequest<void>('/api/auth/logout', {
      method: 'POST',
      skipUnauthorizedHandler: true,
    });

    expect(result).toBeUndefined();
    expect(fetchSpy).toHaveBeenCalledTimes(1);
    const [url, init] = fetchSpy.mock.calls[0]!;
    expect(url).toBe('/api/auth/logout');
    expect(init?.credentials).toBe('include');
    expect((init?.headers as Record<string, string>)['X-XSRF-TOKEN']).toBe('token-inicial');
  });

  it('fetches CSRF token once for simultaneous mutating requests when cookie is absent', async () => {
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = String(input);
      if (url === '/api/auth/csrf') {
        document.cookie = 'XSRF-TOKEN=csrf-gerado';
        return new Response(null, { status: 204 });
      }
      return new Response(JSON.stringify({ ok: true }), {
        status: 200,
        headers: { 'Content-Type': 'application/json' },
      });
    });

    const [resA, resB] = await Promise.all([
      apiRequest<{ ok: boolean }>('/api/admin/a', { method: 'POST', body: { a: 1 } }),
      apiRequest<{ ok: boolean }>('/api/admin/b', { method: 'PUT', body: { b: 2 } }),
    ]);

    expect(resA.ok).toBe(true);
    expect(resB.ok).toBe(true);

    const csrfCalls = fetchSpy.mock.calls.filter(([url]) => url === '/api/auth/csrf');
    expect(csrfCalls).toHaveLength(1);

    const postCall = fetchSpy.mock.calls.find(([url]) => url === '/api/admin/a')!;
    const putCall = fetchSpy.mock.calls.find(([url]) => url === '/api/admin/b')!;
    expect((postCall[1]?.headers as Record<string, string>)['X-XSRF-TOKEN']).toBe('csrf-gerado');
    expect((putCall[1]?.headers as Record<string, string>)['X-XSRF-TOKEN']).toBe('csrf-gerado');
  });

  it('aborts mutating request and clears pending CSRF promise when /api/auth/csrf fails with 500 or network error, allowing retry', async () => {
    const fetchSpy = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ status: 500, message: 'Falha CSRF', fieldErrors: [] }), {
          status: 500,
        }),
      )
      .mockRejectedValueOnce(new TypeError('CSRF network error'))
      .mockImplementationOnce(async (input) => {
        expect(String(input)).toBe('/api/auth/csrf');
        document.cookie = 'XSRF-TOKEN=csrf-recuperado';
        return new Response(null, { status: 204 });
      })
      .mockResolvedValueOnce(new Response(JSON.stringify({ ok: true }), { status: 200 }));

    await expect(
      apiRequest('/api/admin/institutional', { method: 'PUT', body: { ok: true } }),
    ).rejects.toMatchObject({ status: 500, message: 'Falha CSRF' });

    await expect(
      apiRequest('/api/admin/institutional', { method: 'PUT', body: { ok: true } }),
    ).rejects.toThrow('CSRF network error');

    const result = await apiRequest<{ ok: boolean }>('/api/admin/institutional', {
      method: 'PUT',
      body: { ok: true },
    });
    expect(result.ok).toBe(true);

    const calledUrls = fetchSpy.mock.calls.map(([url]) => String(url));
    expect(calledUrls).toEqual([
      '/api/auth/csrf',
      '/api/auth/csrf',
      '/api/auth/csrf',
      '/api/admin/institutional',
    ]);
    const putHeaders = fetchSpy.mock.calls[3]![1]?.headers as Record<string, string>;
    expect(putHeaders['X-XSRF-TOKEN']).toBe('csrf-recuperado');
  });

  it('blocks mutating requests before fetch if XSRF-TOKEN cookie remains absent after /api/auth/csrf', async () => {
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      new Response(null, { status: 204 }),
    );

    await expect(
      apiRequest('/api/admin/institutional', { method: 'PUT', body: { test: 1 } }),
    ).rejects.toMatchObject({
      status: 0,
      message: expect.stringMatching(/CSRF/i),
    });

    expect(fetchSpy).toHaveBeenCalledTimes(1);
    expect(fetchSpy).toHaveBeenCalledWith('/api/auth/csrf', expect.objectContaining({ method: 'GET' }));
  });

  it('sends FormData without forcing Content-Type JSON header while preserving CSRF header', async () => {
    document.cookie = 'XSRF-TOKEN=csrf-upload';
    const formData = new FormData();
    formData.append('file', new File(['abc'], 'foto.jpg', { type: 'image/jpeg' }));

    const fetchSpy = vi
      .spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ id: '7', photoUrl: '/api/public/media/team/foto.jpg' }), {
          status: 200,
        }),
      )
      .mockResolvedValueOnce(
        new Response(
          JSON.stringify({ status: 413, message: 'O arquivo enviado excede o tamanho máximo permitido.', fieldErrors: [] }),
          { status: 413 },
        ),
      );

    const uploaded = await apiRequest<{ id: string; photoUrl: string }>('/api/admin/team/7/photo', {
      method: 'POST',
      body: formData,
    });
    expect(uploaded.photoUrl).toBe('/api/public/media/team/foto.jpg');

    const [, init] = fetchSpy.mock.calls[0]!;
    const headers = init?.headers as Record<string, string>;
    expect(headers['X-XSRF-TOKEN']).toBe('csrf-upload');
    expect(headers['Content-Type']).toBeUndefined();
    expect(init?.body).toBe(formData);

    await expect(
      apiRequest('/api/admin/team/7/photo', { method: 'POST', body: formData }),
    ).rejects.toMatchObject({
      status: 413,
      message: 'O arquivo enviado excede o tamanho máximo permitido.',
    });
  });

  it('uses rotated CSRF cookie on subsequent calls and re-fetches after logout clears cookie', async () => {
    document.cookie = 'XSRF-TOKEN=token-antigo';
    const fetchSpy = vi.spyOn(globalThis, 'fetch').mockImplementation(async (input) => {
      const url = String(input);
      if (url === '/api/auth/login') {
        document.cookie = 'XSRF-TOKEN=token-rotacionado';
        return new Response(JSON.stringify({ id: '1', name: 'Admin', email: 'admin@nupee.edu.br' }), {
          status: 200,
        });
      }
      if (url === '/api/auth/logout') {
        clearCookies();
        return new Response(null, { status: 204 });
      }
      if (url === '/api/auth/csrf') {
        document.cookie = 'XSRF-TOKEN=token-pos-logout';
        return new Response(null, { status: 204 });
      }
      return new Response(JSON.stringify({ saved: true }), { status: 200 });
    });

    await apiRequest('/api/auth/login', {
      method: 'POST',
      body: { email: 'admin@nupee.edu.br', password: 'senhafortenupee' },
      skipUnauthorizedHandler: true,
    });
    expect(getCookie('XSRF-TOKEN')).toBe('token-rotacionado');

    await apiRequest('/api/admin/institutional', { method: 'PUT', body: {} });
    const putHeaders = fetchSpy.mock.calls[1]![1]?.headers as Record<string, string>;
    expect(putHeaders['X-XSRF-TOKEN']).toBe('token-rotacionado');

    await apiRequest('/api/auth/logout', { method: 'POST', skipUnauthorizedHandler: true });
    expect(getCookie('XSRF-TOKEN')).toBeNull();

    await apiRequest('/api/auth/login', {
      method: 'POST',
      body: { email: 'admin@nupee.edu.br', password: 'senhafortenupee' },
      skipUnauthorizedHandler: true,
    });

    const csrfCalls = fetchSpy.mock.calls.filter(([url]) => url === '/api/auth/csrf');
    expect(csrfCalls).toHaveLength(1);
    const secondLoginHeaders = fetchSpy.mock.calls[4]![1]?.headers as Record<string, string>;
    expect(secondLoginHeaders['X-XSRF-TOKEN']).toBe('token-pos-logout');
  });

  it('invokes unauthorizedHandler only on non-skipped 401 and ignores 5xx or network errors', async () => {
    const onUnauthorized = vi.fn();
    setUnauthorizedHandler(onUnauthorized);

    vi.spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ status: 401, message: 'Autenticação necessária.', fieldErrors: [] }), {
          status: 401,
        }),
      )
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ status: 500, message: 'Erro interno', fieldErrors: [] }), {
          status: 500,
        }),
      )
      .mockRejectedValueOnce(new TypeError('Network failure'))
      .mockResolvedValueOnce(
        new Response(JSON.stringify({ status: 401, message: 'Credenciais inválidas.', fieldErrors: [] }), {
          status: 401,
        }),
      );

    await expect(apiRequest('/api/auth/me', { skipUnauthorizedHandler: true })).rejects.toBeInstanceOf(ApiError);
    expect(onUnauthorized).not.toHaveBeenCalled();

    await expect(apiRequest('/api/admin/institutional')).rejects.toBeInstanceOf(ApiError);
    expect(onUnauthorized).not.toHaveBeenCalled();

    await expect(apiRequest('/api/admin/institutional')).rejects.toThrow('Network failure');
    expect(onUnauthorized).not.toHaveBeenCalled();

    await expect(apiRequest('/api/admin/institutional')).rejects.toMatchObject({
      status: 401,
      message: 'Credenciais inválidas.',
    });
    expect(onUnauthorized).toHaveBeenCalledTimes(1);
  });
});
