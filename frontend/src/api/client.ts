import type { ProblemDetailPayload } from './types';

const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL ?? '').replace(/\/$/, '');

/**
 * Structured error thrown for non-2xx responses.
 * Preserves RFC 7807 fields so forms can highlight exact invalid fields
 * and support teams can look up logs by traceId.
 */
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

export async function apiRequest<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const { body, query, headers, ...rest } = options;
  const url = buildUrl(path, query);

  const response = await fetch(url, {
    ...rest,
    credentials: 'include', // Ready for HttpOnly refresh cookies in Milestone 3
    headers: {
      Accept: 'application/json',
      ...(body !== undefined ? { 'Content-Type': 'application/json' } : {}),
      ...headers,
    },
    body: body !== undefined ? JSON.stringify(body) : undefined,
  });

  if (!response.ok) {
    let payload: ProblemDetailPayload = {};
    try {
      payload = (await response.json()) as ProblemDetailPayload;
    } catch {
      // Response body wasn't JSON (e.g., proxy down)
    }
    throw new ApiError(response.status, payload, response.statusText || 'Unexpected network error');
  }

  if (response.status === 204) {
    return undefined as T;
  }
  return (await response.json()) as T;
}
