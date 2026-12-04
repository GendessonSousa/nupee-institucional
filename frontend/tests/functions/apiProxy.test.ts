// @vitest-environment node
import { afterEach, describe, expect, it, vi } from 'vitest';
import { onRequest, resolveBackendOrigin, type PagesFunctionContext } from '../../functions/api/[[path]]';

const DEFAULT_BACKEND = 'https://nupee-backend.example.onrender.com';

function createContext(
  request: Request,
  backendOrigin: string | null = DEFAULT_BACKEND,
): PagesFunctionContext {
  return {
    request,
    env: backendOrigin === null ? {} : { BACKEND_ORIGIN: backendOrigin },
  };
}

function buildMultiCookieHeaders(cookies: string[], extra: Record<string, string> = {}): Headers {
  const headers = new Headers(extra);
  for (const cookie of cookies) {
    headers.append('Set-Cookie', cookie);
  }
  return headers;
}

describe('Cloudflare Pages Function proxy (/api/[[path]])', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('1. encaminha GET preservando pathname, rota exata /api e query string', async () => {
    const fetchMock = vi.fn().mockImplementation(
      async () =>
        new Response(JSON.stringify({ ok: true }), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        }),
    );
    vi.stubGlobal('fetch', fetchMock);

    const request = new Request('https://nupee.pages.dev/api/public/team?active=true&order=asc', {
      method: 'GET',
    });

    const response = await onRequest(createContext(request));

    expect(response.status).toBe(200);
    expect(await response.json()).toEqual({ ok: true });
    expect(fetchMock).toHaveBeenCalledTimes(1);

    const [targetUrl, init] = fetchMock.mock.calls[0] as [string, RequestInit];
    expect(targetUrl).toBe('https://nupee-backend.example.onrender.com/api/public/team?active=true&order=asc');
    expect(init.method).toBe('GET');
    expect(init.body).toBeUndefined();

    // Rota exata /api também é encaminhada corretamente
    const exactApiRequest = new Request('https://nupee.pages.dev/api?ping=1', { method: 'HEAD' });
    await onRequest(createContext(exactApiRequest));
    const [exactTargetUrl, exactInit] = fetchMock.mock.calls[1] as [string, RequestInit];
    expect(exactTargetUrl).toBe('https://nupee-backend.example.onrender.com/api?ping=1');
    expect(exactInit.method).toBe('HEAD');
    expect(exactInit.body).toBeUndefined();
  });

  it('2. encaminha POST preservando método, cabeçalhos e corpo JSON', async () => {
    let capturedBody = '';
    let capturedHeaders: Headers | null = null;
    const fetchMock = vi.fn(async (_url: string, init?: RequestInit) => {
      capturedHeaders = new Headers(init?.headers);
      capturedBody = init?.body ? await new Response(init.body).text() : '';
      return new Response(JSON.stringify({ id: '1' }), {
        status: 201,
        headers: { 'Content-Type': 'application/json' },
      });
    });
    vi.stubGlobal('fetch', fetchMock);

    const payload = JSON.stringify({ name: 'Docente Teste', category: 'FACULTY' });
    const request = new Request('https://nupee.pages.dev/api/admin/team', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Accept: 'application/json',
        Authorization: 'Bearer custom-token',
      },
      body: payload,
    });

    const response = await onRequest(createContext(request));

    expect(response.status).toBe(201);
    expect(await response.json()).toEqual({ id: '1' });
    expect(capturedBody).toBe(payload);
    expect(capturedHeaders?.get('Content-Type')).toBe('application/json');
    expect(capturedHeaders?.get('Accept')).toBe('application/json');
    expect(capturedHeaders?.get('Authorization')).toBe('Bearer custom-token');
  });

  it('3. encaminha PUT e PATCH corretamente com corpo e método originais', async () => {
    const capturedCalls: Array<{ method: string; url: string; body: string }> = [];
    const fetchMock = vi.fn(async (url: string, init?: RequestInit) => {
      capturedCalls.push({
        method: init?.method ?? '',
        url,
        body: init?.body ? await new Response(init.body).text() : '',
      });
      return new Response(JSON.stringify({ updated: true }), {
        status: 200,
        headers: { 'Content-Type': 'application/json' },
      });
    });
    vi.stubGlobal('fetch', fetchMock);

    await onRequest(
      createContext(
        new Request('https://nupee.pages.dev/api/admin/institutional', {
          method: 'PUT',
          headers: { 'Content-Type': 'application/json' },
          body: '{"heroEyebrow":"NUPEE"}',
        }),
      ),
    );

    await onRequest(
      createContext(
        new Request('https://nupee.pages.dev/api/admin/team/5/status', {
          method: 'PATCH',
          headers: { 'Content-Type': 'application/json' },
          body: '{"active":false}',
        }),
      ),
    );

    expect(capturedCalls).toEqual([
      {
        method: 'PUT',
        url: 'https://nupee-backend.example.onrender.com/api/admin/institutional',
        body: '{"heroEyebrow":"NUPEE"}',
      },
      {
        method: 'PATCH',
        url: 'https://nupee-backend.example.onrender.com/api/admin/team/5/status',
        body: '{"active":false}',
      },
    ]);
  });

  it('4. encaminha DELETE preservando método e retorno 200/204', async () => {
    const fetchMock = vi.fn().mockResolvedValue(new Response(null, { status: 204 }));
    vi.stubGlobal('fetch', fetchMock);

    const request = new Request('https://nupee.pages.dev/api/admin/team/10/photo', {
      method: 'DELETE',
      headers: {
        Cookie: 'JSESSIONID=sid123; XSRF-TOKEN=csrf123',
        'X-XSRF-TOKEN': 'csrf123',
      },
    });

    const response = await onRequest(createContext(request));

    expect(response.status).toBe(204);
    const [url, init] = fetchMock.mock.calls[0] as [string, RequestInit];
    expect(url).toBe('https://nupee-backend.example.onrender.com/api/admin/team/10/photo');
    expect(init.method).toBe('DELETE');
  });

  it('5. preserva Content-Type com boundary e stream binário em upload multipart', async () => {
    const boundary = '----NupeeProxyBoundary98765';
    const rawMultipart =
      `--${boundary}\r\n` +
      'Content-Disposition: form-data; name="file"; filename="avatar.png"\r\n' +
      'Content-Type: image/png\r\n\r\n' +
      'PNG_BINARY_CONTENT' +
      `\r\n--${boundary}--\r\n`;

    let forwardedContentType: string | null = null;
    let forwardedBytes = new Uint8Array();
    const fetchMock = vi.fn(async (_url: string, init?: RequestInit) => {
      forwardedContentType = new Headers(init?.headers).get('Content-Type');
      forwardedBytes = new Uint8Array(await new Response(init?.body).arrayBuffer());
      return new Response(JSON.stringify({ photoUrl: '/api/public/media/team/abc.jpg' }), {
        status: 200,
        headers: { 'Content-Type': 'application/json' },
      });
    });
    vi.stubGlobal('fetch', fetchMock);

    const request = new Request('https://nupee.pages.dev/api/admin/team/3/photo', {
      method: 'POST',
      headers: {
        'Content-Type': `multipart/form-data; boundary=${boundary}`,
      },
      body: new TextEncoder().encode(rawMultipart),
    });

    const response = await onRequest(createContext(request));

    expect(response.status).toBe(200);
    expect(forwardedContentType).toBe(`multipart/form-data; boundary=${boundary}`);
    expect(new TextDecoder().decode(forwardedBytes)).toBe(rawMultipart);
  });

  it('6, 7 e 8. preserva Cookie, X-XSRF-TOKEN e Origin; não encaminha Host e sobrescreve X-Forwarded-*', async () => {
    let capturedHeaders: Headers | null = null;
    const fetchMock = vi.fn(async (_url: string, init?: RequestInit) => {
      capturedHeaders = new Headers(init?.headers);
      return new Response(null, { status: 204 });
    });
    vi.stubGlobal('fetch', fetchMock);

    const request = new Request('https://nupee.pages.dev/api/auth/logout', {
      method: 'POST',
      headers: {
        Host: 'nupee.pages.dev',
        Origin: 'https://nupee.pages.dev',
        Cookie: 'JSESSIONID=sess-abc; XSRF-TOKEN=xsrf-xyz',
        'X-XSRF-TOKEN': 'xsrf-xyz',
        Connection: 'keep-alive',
        'X-Forwarded-Host': 'spoofed.evil.com',
        'X-Forwarded-Proto': 'http',
      },
    });

    await onRequest(createContext(request));

    expect(capturedHeaders?.get('Cookie')).toBe('JSESSIONID=sess-abc; XSRF-TOKEN=xsrf-xyz');
    expect(capturedHeaders?.get('X-XSRF-TOKEN')).toBe('xsrf-xyz');
    expect(capturedHeaders?.get('Origin')).toBe('https://nupee.pages.dev');
    expect(capturedHeaders?.has('Host')).toBe(false);
    expect(capturedHeaders?.has('Connection')).toBe(false);
    expect(capturedHeaders?.get('X-Forwarded-Host')).toBe('nupee.pages.dev');
    expect(capturedHeaders?.get('X-Forwarded-Proto')).toBe('https');
  });

  it('9 e 10. preserva múltiplos Set-Cookie separados sem concatenar e mantém Secure, HttpOnly, SameSite, Path, Max-Age e Expires intactos', async () => {
    const jsessionCookie =
      'JSESSIONID=rotacionado-999; Path=/; Max-Age=1800; Expires=Fri, 04 Dec 2026 13:30:00 GMT; HttpOnly; Secure; SameSite=Lax';
    const xsrfCookie =
      'XSRF-TOKEN=token-novo-777; Path=/; Secure; SameSite=Lax';

    const upstreamHeaders = buildMultiCookieHeaders([jsessionCookie, xsrfCookie], {
      'Content-Type': 'application/json',
      'Cache-Control': 'no-cache, no-store, max-age=0',
      ETag: '"etag-v1"',
      Location: '/admin/institucional',
      'Transfer-Encoding': 'chunked',
    });

    const fetchMock = vi.fn().mockResolvedValue(
      new Response(JSON.stringify({ id: '1', email: 'admin@nupee.edu.br' }), {
        status: 200,
        headers: upstreamHeaders,
      }),
    );
    vi.stubGlobal('fetch', fetchMock);

    const request = new Request('https://nupee.pages.dev/api/auth/login', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: '{"email":"admin@nupee.edu.br","password":"secret"}',
    });

    const response = await onRequest(createContext(request));
    const returnedCookies = response.headers.getSetCookie();

    expect(returnedCookies).toHaveLength(2);
    expect(returnedCookies).toEqual([jsessionCookie, xsrfCookie]);
    expect(returnedCookies[0]).not.toContain('Domain=');
    expect(returnedCookies[1]).not.toContain('Domain=');
    expect(response.headers.get('Content-Type')).toBe('application/json');
    expect(response.headers.get('Cache-Control')).toBe('no-cache, no-store, max-age=0');
    expect(response.headers.get('ETag')).toBe('"etag-v1"');
    expect(response.headers.get('Location')).toBe('/admin/institucional');
    expect(response.headers.has('Transfer-Encoding')).toBe(false);
  });

  it('11 e 12. retransmite status e corpo para respostas 401, 403, 404, 413 e 500 sem mascarar contrato da API', async () => {
    for (const status of [401, 403, 404, 413, 500]) {
      const errorPayload = JSON.stringify({
        timestamp: '2026-12-04T12:00:00Z',
        status,
        message: `Erro ${status}`,
        fieldErrors: [],
      });

      vi.stubGlobal(
        'fetch',
        vi.fn().mockResolvedValue(
          new Response(errorPayload, {
            status,
            headers: { 'Content-Type': 'application/json' },
          }),
        ),
      );

      const response = await onRequest(
        createContext(new Request('https://nupee.pages.dev/api/admin/team')),
      );

      expect(response.status).toBe(status);
      expect(await response.json()).toEqual(JSON.parse(errorPayload));
    }
  });

  it('13. retorna erro HTTP 500 genérico sem expor configuração quando BACKEND_ORIGIN está ausente ou inválida', async () => {
    const fetchMock = vi.fn();
    vi.stubGlobal('fetch', fetchMock);

    const invalidOrigins: Array<string | null> = [
      null,
      '',
      '   ',
      'http://insecure.onrender.com',
      'ftp://invalid.onrender.com',
      'https://user:secret@backend.onrender.com',
      'https://backend.onrender.com/api',
      'https://backend.onrender.com/',
      'https://backend.onrender.com?foo=bar',
      'https://backend.onrender.com#frag',
    ];

    expect(resolveBackendOrigin(undefined)).toBeNull();

    for (const invalid of invalidOrigins) {
      expect(resolveBackendOrigin(invalid ?? undefined)).toBeNull();
      const response = await onRequest(
        createContext(new Request('https://nupee.pages.dev/api/health'), invalid),
      );
      expect(response.status).toBe(500);
      const bodyText = await response.text();
      const parsed = JSON.parse(bodyText) as { status: number; message: string; fieldErrors: unknown[] };
      expect(parsed.status).toBe(500);
      expect(parsed.message).toBe('Configuração interna do servidor indisponível.');
      expect(parsed.fieldErrors).toEqual([]);
      if (invalid) {
        expect(bodyText).not.toContain(invalid);
      }
    }

    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('14. retorna 502 genérico sem vazar detalhes internos quando fetch falha na conexão com o backend', async () => {
    const fetchMock = vi
      .fn()
      .mockRejectedValue(new TypeError('connect ECONNREFUSED 10.0.0.5:10000 secret-internal-host'));
    vi.stubGlobal('fetch', fetchMock);

    const response = await onRequest(
      createContext(new Request('https://nupee.pages.dev/api/public/institutional')),
    );

    expect(response.status).toBe(502);
    expect(response.headers.get('Cache-Control')).toBe('no-store');
    const bodyText = await response.text();
    const parsed = JSON.parse(bodyText) as { status: number; message: string; fieldErrors: unknown[] };
    expect(parsed.status).toBe(502);
    expect(parsed.message).toBe('Não foi possível comunicar com o servidor da aplicação.');
    expect(parsed.fieldErrors).toEqual([]);
    expect(bodyText).not.toContain('ECONNREFUSED');
    expect(bodyText).not.toContain('secret-internal-host');
    expect(bodyText).not.toContain(DEFAULT_BACKEND);
  });

  it('15. usa redirect: manual e retorna resposta 302 com Location sem seguir redirecionamento automaticamente', async () => {
    const fetchMock = vi.fn().mockResolvedValue(
      new Response(null, {
        status: 302,
        headers: { Location: 'https://external.example.com/callback' },
      }),
    );
    vi.stubGlobal('fetch', fetchMock);

    const response = await onRequest(
      createContext(new Request('https://nupee.pages.dev/api/auth/me')),
    );

    const [, init] = fetchMock.mock.calls[0] as [string, RequestInit];
    expect(init.redirect).toBe('manual');
    expect(response.status).toBe(302);
    expect(response.headers.get('Location')).toBe('https://external.example.com/callback');
  });
});
