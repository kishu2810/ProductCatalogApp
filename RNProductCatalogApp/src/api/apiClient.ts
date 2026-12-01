import { ApiError } from '../types';

export const BASE_URL = 'https://dummyjson.com';
const DEFAULT_TIMEOUT_MS = 15_000;

type HttpMethod = 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';

export interface RequestOptions {
  method?: HttpMethod;
  body?: unknown;
  headers?: Record<string, string>;
  /** Bearer token; added as an Authorization header when present. */
  token?: string;
  /** External cancellation (e.g. from a component unmount). */
  signal?: AbortSignal;
  timeoutMs?: number;
}

/**
 * Validates an unknown JSON payload and narrows it to T.
 * Each API module supplies one so that malformed responses never reach the UI.
 */
export type Validator<T> = (data: unknown) => data is T;

function extractServerMessage(data: unknown): string | undefined {
  if (data && typeof data === 'object' && 'message' in data) {
    const { message } = data as { message: unknown };
    if (typeof message === 'string' && message.length > 0) {
      return message;
    }
  }
  return undefined;
}

const NOT_JSON = Symbol('NOT_JSON');

/** Parses a response body; returns NOT_JSON instead of throwing on malformed JSON. */
function parseBody(text: string): unknown {
  if (text.length === 0) {
    return undefined;
  }
  try {
    return JSON.parse(text);
  } catch {
    return NOT_JSON;
  }
}

/**
 * Centralized fetch wrapper: base URL, JSON headers, auth, timeout,
 * error normalization and response validation.
 *
 * The timeout and the caller's AbortSignal cover the whole exchange — including
 * reading the body — and every failure surfaces as an ApiError.
 */
export async function request<T>(
  path: string,
  validate: Validator<T>,
  options: RequestOptions = {},
): Promise<T> {
  const {
    method = 'GET',
    body,
    headers,
    token,
    signal,
    timeoutMs = DEFAULT_TIMEOUT_MS,
  } = options;

  const controller = new AbortController();
  let timedOut = false;
  const timeoutId = setTimeout(() => {
    timedOut = true;
    controller.abort();
  }, timeoutMs);

  const onExternalAbort = () => controller.abort();
  if (signal) {
    if (signal.aborted) {
      controller.abort();
    } else {
      signal.addEventListener('abort', onExternalAbort);
    }
  }

  let status: number;
  let ok: boolean;
  let text: string;
  try {
    const response = await fetch(`${BASE_URL}${path}`, {
      method,
      headers: {
        Accept: 'application/json',
        ...(body !== undefined ? { 'Content-Type': 'application/json' } : {}),
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
        ...headers,
      },
      body: body !== undefined ? JSON.stringify(body) : undefined,
      signal: controller.signal,
    });
    status = response.status;
    ok = response.ok;
    text = await response.text();
  } catch {
    if (timedOut) {
      throw new ApiError('timeout', 'The request timed out. Please try again.');
    }
    if (controller.signal.aborted) {
      throw new ApiError('cancelled', 'The request was cancelled.');
    }
    throw new ApiError(
      'network',
      'Unable to reach the server. Check your internet connection.',
    );
  } finally {
    clearTimeout(timeoutId);
    signal?.removeEventListener('abort', onExternalAbort);
  }

  const data = parseBody(text);

  if (!ok) {
    // Error bodies may be non-JSON (e.g. an HTML 502 from a proxy): report the status.
    throw new ApiError(
      'http',
      extractServerMessage(data) ?? `Request failed with status ${status}.`,
      status,
    );
  }

  if (data === NOT_JSON) {
    throw new ApiError(
      'invalid_response',
      'The server returned a response that could not be read.',
      status,
    );
  }

  if (!validate(data)) {
    throw new ApiError(
      'invalid_response',
      'The server returned an unexpected response.',
      status,
    );
  }

  return data;
}

// ---------- Small reusable validation helpers ----------

export const isObject = (v: unknown): v is Record<string, unknown> =>
  typeof v === 'object' && v !== null && !Array.isArray(v);

export const isString = (v: unknown): v is string => typeof v === 'string';

export const isFiniteNumber = (v: unknown): v is number =>
  typeof v === 'number' && Number.isFinite(v);
