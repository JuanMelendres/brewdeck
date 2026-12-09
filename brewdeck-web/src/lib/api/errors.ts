import { ApiError } from './client';

/**
 * For a 429 from the auth rate limiter, the server's message (e.g. "Too many attempts. Try again in
 * 3 minutes."); otherwise null, so callers fall back to their own wording.
 */
export function rateLimitMessage(error: unknown): string | null {
  return error instanceof ApiError && error.status === 429 ? error.message : null;
}

/**
 * Which Turnstile failure the API reported (ADR-025): `failed` for a missing, invalid or reused
 * token (400 CAPTCHA_FAILED), `unavailable` when it could not be checked (503 CAPTCHA_UNAVAILABLE).
 */
export function captchaError(error: unknown): 'failed' | 'unavailable' | null {
  if (!(error instanceof ApiError)) return null;
  if (error.code === 'CAPTCHA_FAILED') return 'failed';
  if (error.code === 'CAPTCHA_UNAVAILABLE') return 'unavailable';
  return null;
}
