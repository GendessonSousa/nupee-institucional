export interface PagesEnv {
  BACKEND_ORIGIN?: string;
}

export interface PagesFunctionContext {
  request: Request;
  env: PagesEnv;
}

const HOP_BY_HOP_HEADERS = new Set([
  'connection',
  'keep-alive',
  'proxy-authenticate',
  'proxy-authorization',
  'te',
  'trailers',
  'transfer-encoding',
  'upgrade',
]);

const STRIPPED_REQUEST_HEADERS = new Set([
  ...HOP_BY_HOP_HEADERS,
  'host',
  'content-length',
  'x-forwarded-host',
  'x-forwarded-proto',
  'x-forwarded-port',
  'forwarded',
]);

function jsonErrorResponse(status: number, message: string): Response {
  return new Response(
    JSON.stringify({
      timestamp: new Date().toISOString(),
      status,
      message,
      fieldErrors: [],
    }),
    {
      status,
      headers: {
        'Content-Type': 'application/json; charset=utf-8',
        'Cache-Control': 'no-store',
      },
    },
  );
}

export function resolveBackendOrigin(rawOrigin?: string): string | null {
  if (!rawOrigin) {
    return null;
  }

  const trimmed = rawOrigin.trim();
  if (!trimmed || trimmed.includes('?') || trimmed.includes('#') || trimmed.endsWith('/')) {
    return null;
  }

  let parsed: URL;
  try {
    parsed = new URL(trimmed);
  } catch {
    return null;
  }

  if (parsed.protocol !== 'https:') {
    return null;
  }

  if (parsed.username !== '' || parsed.password !== '') {
    return null;
  }

  if (!parsed.hostname) {
    return null;
  }

  if (parsed.pathname !== '/' || parsed.search !== '' || parsed.hash !== '') {
    return null;
  }

  return parsed.origin;
}

function buildUpstreamHeaders(request: Request, incomingUrl: URL): Headers {
  const headers = new Headers();

  request.headers.forEach((value, name) => {
    const normalized = name.toLowerCase();
    if (STRIPPED_REQUEST_HEADERS.has(normalized)) {
      return;
    }
    headers.append(name, value);
  });

  headers.set('X-Forwarded-Host', incomingUrl.host);
  headers.set('X-Forwarded-Proto', incomingUrl.protocol.replace(/:$/, ''));

  return headers;
}

function buildClientResponseHeaders(upstreamHeaders: Headers): Headers {
  const headers = new Headers();

  upstreamHeaders.forEach((value, name) => {
    const normalized = name.toLowerCase();
    if (HOP_BY_HOP_HEADERS.has(normalized) || normalized === 'set-cookie') {
      return;
    }
    headers.append(name, value);
  });

  if (typeof upstreamHeaders.getSetCookie === 'function') {
    for (const cookie of upstreamHeaders.getSetCookie()) {
      headers.append('Set-Cookie', cookie);
    }
  }

  if (!headers.has('Cache-Control')) {
    headers.set('Cache-Control', 'no-store');
  }

  return headers;
}

export async function onRequest(context: PagesFunctionContext): Promise<Response> {
  const backendOrigin = resolveBackendOrigin(context.env?.BACKEND_ORIGIN);
  if (!backendOrigin) {
    return jsonErrorResponse(500, 'Configuração interna do servidor indisponível.');
  }

  const { request } = context;
  const incomingUrl = new URL(request.url);
  const targetUrl = `${backendOrigin}${incomingUrl.pathname}${incomingUrl.search}`;
  const method = request.method.toUpperCase();
  const hasBody = method !== 'GET' && method !== 'HEAD' && request.body !== null;

  const upstreamInit: RequestInit & { duplex?: 'half' } = {
    method,
    headers: buildUpstreamHeaders(request, incomingUrl),
    redirect: 'manual',
    ...(hasBody ? { body: request.body, duplex: 'half' } : {}),
  };

  let upstreamResponse: Response;
  try {
    upstreamResponse = await fetch(targetUrl, upstreamInit);
  } catch {
    return jsonErrorResponse(502, 'Não foi possível comunicar com o servidor da aplicação.');
  }

  return new Response(upstreamResponse.body, {
    status: upstreamResponse.status,
    statusText: upstreamResponse.statusText,
    headers: buildClientResponseHeaders(upstreamResponse.headers),
  });
}
