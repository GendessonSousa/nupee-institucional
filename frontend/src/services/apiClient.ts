import { ApiError, type ApiErrorResponse, type FieldErrorResponse } from '../types/api';

const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL ?? '').trim().replace(/\/+$/, '');
const MUTATING_METHODS = new Set(['POST', 'PUT', 'PATCH', 'DELETE']);

type HttpMethod = 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';

export interface ApiRequestOptions {
  method?: HttpMethod;
  body?: unknown;
  skipUnauthorizedHandler?: boolean;
  signal?: AbortSignal;
}

let unauthorizedHandler: (() => void) | null = null;
let pendingCsrfPromise: Promise<string | null> | null = null;

export function setUnauthorizedHandler(handler: (() => void) | null): void {
  unauthorizedHandler = handler;
}

export function resetApiClientState(): void {
  unauthorizedHandler = null;
  pendingCsrfPromise = null;
}

export function getCookie(name: string): string | null {
  const cookies = document.cookie ? document.cookie.split(';') : [];
  for (const entry of cookies) {
    const separatorIndex = entry.indexOf('=');
    if (separatorIndex < 0) {
      continue;
    }
    const cookieName = entry.slice(0, separatorIndex).trim();
    if (cookieName === name) {
      const rawValue = entry.slice(separatorIndex + 1).trim();
      if (!rawValue) {
        return null;
      }
      try {
        return decodeURIComponent(rawValue);
      } catch {
        return rawValue;
      }
    }
  }
  return null;
}

export function resolveApiUrl(path: string): string {
  if (/^https?:\/\//i.test(path)) {
    return path;
  }
  const normalizedPath = path.startsWith('/') ? path : `/${path}`;
  return `${API_BASE_URL}${normalizedPath}`;
}

export async function ensureCsrfToken(): Promise<string> {
  const existingToken = getCookie('XSRF-TOKEN');
  if (existingToken) {
    return existingToken;
  }

  if (!pendingCsrfPromise) {
    pendingCsrfPromise = (async () => {
      const response = await fetch(resolveApiUrl('/api/auth/csrf'), {
        method: 'GET',
        credentials: 'include',
        headers: {
          Accept: 'application/json',
        },
      });
      if (!response.ok) {
        throw await parseApiError(response);
      }
      const token = getCookie('XSRF-TOKEN');
      if (!token) {
        throw new ApiError(
          0,
          'Não foi possível obter o token de proteção CSRF. Verifique se os cookies estão habilitados e tente novamente.',
        );
      }
      return token;
    })().finally(() => {
      pendingCsrfPromise = null;
    });
  }

  const resolvedToken = await pendingCsrfPromise;
  const availableToken = getCookie('XSRF-TOKEN') ?? resolvedToken;
  if (!availableToken) {
    throw new ApiError(
      0,
      'Não foi possível obter o token de proteção CSRF. Verifique se os cookies estão habilitados e tente novamente.',
    );
  }
  return availableToken;
}

function defaultMessageForStatus(status: number): string {
  if (status === 401) {
    return 'Autenticação necessária.';
  }
  if (status === 403) {
    return 'Acesso negado ou token CSRF inválido.';
  }
  if (status === 404) {
    return 'Recurso não encontrado.';
  }
  if (status >= 500) {
    return 'Ocorreu um erro interno no servidor. Tente novamente mais tarde.';
  }
  return 'Não foi possível concluir a requisição.';
}

async function parseApiError(response: Response): Promise<ApiError> {
  const fallbackMessage = defaultMessageForStatus(response.status);
  try {
    const rawText = await response.text();
    if (!rawText) {
      return new ApiError(response.status, fallbackMessage);
    }
    const parsed = JSON.parse(rawText) as Partial<ApiErrorResponse>;
    const message =
      typeof parsed.message === 'string' && parsed.message.trim().length > 0
        ? parsed.message
        : fallbackMessage;
    const fieldErrors: FieldErrorResponse[] = Array.isArray(parsed.fieldErrors)
      ? parsed.fieldErrors.filter(
          (item): item is FieldErrorResponse =>
            Boolean(item) &&
            typeof item.field === 'string' &&
            typeof item.message === 'string',
        )
      : [];
    return new ApiError(response.status, message, fieldErrors);
  } catch {
    return new ApiError(response.status, fallbackMessage);
  }
}

export async function apiRequest<T>(path: string, options: ApiRequestOptions = {}): Promise<T> {
  const method = options.method ?? 'GET';
  const headers: Record<string, string> = {
    Accept: 'application/json',
  };

  if (MUTATING_METHODS.has(method)) {
    await ensureCsrfToken();
    const csrfToken = getCookie('XSRF-TOKEN');
    if (!csrfToken) {
      throw new ApiError(
        0,
        'Não foi possível obter o token de proteção CSRF. Verifique se os cookies estão habilitados e tente novamente.',
      );
    }
    headers['X-XSRF-TOKEN'] = csrfToken;
  }

  let body: BodyInit | undefined;
  if (options.body instanceof FormData) {
    body = options.body;
  } else if (options.body !== undefined) {
    headers['Content-Type'] = 'application/json';
    body = JSON.stringify(options.body);
  }

  const response = await fetch(resolveApiUrl(path), {
    method,
    credentials: 'include',
    headers,
    body,
    signal: options.signal,
  });

  if (!response.ok) {
    const error = await parseApiError(response);
    if (error.status === 401 && !options.skipUnauthorizedHandler) {
      unauthorizedHandler?.();
    }
    throw error;
  }

  if (response.status === 204) {
    return undefined as T;
  }

  const text = await response.text();
  if (!text) {
    return undefined as T;
  }

  return JSON.parse(text) as T;
}
