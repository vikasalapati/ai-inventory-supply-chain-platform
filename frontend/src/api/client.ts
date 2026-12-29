import type { ProblemDetailPayload } from './types';
import { getAccessToken, setAccessToken } from '@/features/auth/tokenStore';

const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL ?? '').replace(/\/$/, '');
const CSRF_HEADER_NAME = 'X-Requested-With';
const CSRF_HEADER_VALUE = 'ChainPulse';

export class ApiError extends Error {
  readonly status: number;
  readonly title: string;
  readonly traceId?: string;
  readonly fieldErrors: Record<string, string>;

  constructor(status: number, payload: ProblemDetailPayload, fallbackMessage: string) {
    super(payload.detail ?? fallbackMessage);
    this.name = 'ApiError';
    this.status = status;
    this.title = payload.title ?? `Request failed (${status})`;
    this.traceId = payload.traceId;
    this.fieldErrors = payload.errors ?? {};
  }
}

export interface RequestOptions extends Omit<RequestInit, 'body'> {
  body?: unknown;
  query?: Record<string, string | number | boolean | null | undefined>;
  skipAuthRefresh?: boolean;
}

type RefreshListener = () => void;
let onSessionExpired: RefreshListener | null = null;
let refreshInFlight: Promise<string | null> | null = null;

export function registerSessionExpiredHandler(handler: RefreshListener | null): void {
  onSessionExpired = handler;
}

function buildUrl(path: string, query?: RequestOptions['query']): string {
  const url = `${API_BASE_URL}${path}`;
  if (!query) return url;
  const params = new URLSearchParams();
  for (const [key, value] of Object.entries(query)) {
    if (value !== undefined && value !== null && value !== '') {
      params.set(key, String(value));
    }
  }
  const qs = params.toString();
  return qs ? `${url}?${qs}` : url;
}

/**
 * Single-flight refresh helper: if 4 parallel API requests expire simultaneously,
 * they all share ONE /api/v1/auth/refresh network call instead of racing and
 * triggering refresh-token reuse detection!
 */
export async function refreshAccessTokenSingleFlight(): Promise<string | null> {
  if (!refreshInFlight) {
    refreshInFlight = (async () => {
      try {
        const res = await fetch(buildUrl('/api/v1/auth/refresh'), {
          method: 'POST',
          credentials: 'include',
          headers: {
            Accept: 'application/json',
            [CSRF_HEADER_NAME]: CSRF_HEADER_VALUE,
          },
        });
        if (!res.ok) {
          setAccessToken(null);
          return null;
        }
        const data = (await res.json()) as { accessToken: string };
        setAccessToken(data.accessToken);
        return data.accessToken;
      } catch {
        setAccessToken(null);
        return null;
      } finally {
        refreshInFlight = null;
      }
    })();
  }
  return refreshInFlight;
}

export async function apiRequest<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const { body, query, headers, skipAuthRefresh = false, ...rest } = options;
  const url = buildUrl(path, query);

  const performFetch = (token: string | null) => {
    const isFormData = typeof FormData !== 'undefined' && body instanceof FormData;
    return fetch(url, {
      ...rest,
      credentials: 'include',
      headers: {
        Accept: 'application/json',
        [CSRF_HEADER_NAME]: CSRF_HEADER_VALUE,
        ...(body !== undefined && !isFormData ? { 'Content-Type': 'application/json' } : {}),
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
        ...headers,
      },
      body: body === undefined ? undefined : isFormData ? body : JSON.stringify(body),
    });
  };

  let response = await performFetch(getAccessToken());

  const isAuthEndpoint =
    path.startsWith('/api/v1/auth/login') ||
    path.startsWith('/api/v1/auth/refresh') ||
    path.startsWith('/api/v1/auth/logout');

  if (response.status === 401 && !skipAuthRefresh && !isAuthEndpoint) {
    const newToken = await refreshAccessTokenSingleFlight();
    if (newToken) {
      response = await performFetch(newToken);
    } else {
      onSessionExpired?.();
    }
  }

  if (!response.ok) {
    let payload: ProblemDetailPayload = {};
    try {
      payload = (await response.json()) as ProblemDetailPayload;
    } catch {
      // Response body wasn't JSON
    }
    throw new ApiError(response.status, payload, response.statusText || 'Unexpected network error');
  }

  if (response.status === 204) {
    return undefined as T;
  }
  return (await response.json()) as T;
}
